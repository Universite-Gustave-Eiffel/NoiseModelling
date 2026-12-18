/**
 * NoiseModelling is a library capable of producing noise maps. It can be freely used either for research and education, as well as by experts in a professional use.
 * <p>
 * NoiseModelling is distributed under GPL 3 license. You can read a copy of this License in the file LICENCE provided with this software.
 * <p>
 * Official webpage : http://noise-planet.org/noisemodelling.html
 * Contact: contact@noise-planet.org
 */

package org.noise_planet.noisemodelling.pathfinder;

import org.apache.commons.math3.geometry.euclidean.threed.Line;
import org.apache.commons.math3.geometry.euclidean.threed.Plane;
import org.apache.commons.math3.util.IntegerSequence;
import org.h2gis.api.EmptyProgressVisitor;
import org.h2gis.api.ProgressVisitor;
import org.locationtech.jts.algorithm.*;
import org.locationtech.jts.geom.*;
import org.locationtech.jts.geom.impl.CoordinateArraySequenceFactory;
import org.locationtech.jts.geom.prep.PreparedGeometry;
import org.locationtech.jts.geom.prep.PreparedGeometryFactory;
import org.locationtech.jts.io.WKTWriter;
import org.locationtech.jts.math.Vector3D;
import org.locationtech.jts.operation.buffer.BufferParameters;
import org.locationtech.jts.triangulate.quadedge.Vertex;
import org.noise_planet.noisemodelling.pathfinder.profilebuilder.ProfileBuilder;
import org.noise_planet.noisemodelling.pathfinder.path.*;
import org.noise_planet.noisemodelling.pathfinder.path.MirrorReceiversCompute;
import org.noise_planet.noisemodelling.pathfinder.path.MirrorReceiver;
import org.noise_planet.noisemodelling.pathfinder.profilebuilder.*;
import org.noise_planet.noisemodelling.pathfinder.utils.geometry.Orientation;
import org.noise_planet.noisemodelling.pathfinder.utils.geometry.JTSUtility;
import org.noise_planet.noisemodelling.pathfinder.utils.profiler.ProfilerThread;
import org.noise_planet.noisemodelling.pathfinder.utils.profiler.ReceiverStatsMetric;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static java.lang.Double.isNaN;
import static java.lang.Math.*;
import static org.noise_planet.noisemodelling.pathfinder.PathFinder.ComputationSide.LEFT;

/**
 * @author Nicolas Fortin
 * @author Pierre Aumond
 * @author Sylvain Palominos
 */
public class PathFinder {
    // distance from wall for reflection points and diffraction points
    private static final double NAVIGATION_POINT_DISTANCE_FROM_WALLS = ProfileBuilder.MILLIMETER;
    private static final double epsilon = 1e-7;
    private static final double MAX_RATIO_HULL_DIRECT_PATH = 4;
    public static final Logger LOGGER = LoggerFactory.getLogger(PathFinder.class);
    /** Progression information */
    public ProgressVisitor progressVisitor;

    private static final GeometryFactory GEOMETRY_FACTORY = new GeometryFactory();

    public Scene getData() {
        return data;
    }
    /** Propagation data to use for computation. */
    private final Scene data;

    /** Number of thread used for ray computation. */
    private int threadCount ;
    private ProfilerThread profilerThread;

    /**
     * Create new instance from the propagation data.
     * @param data Propagation data used for ray computation.
     */
    public PathFinder(Scene data, ProgressVisitor progressVisitor) {
        this.data = data;
        this.threadCount = Runtime.getRuntime().availableProcessors();
        this.progressVisitor = progressVisitor;
    }

    /**
     * Create new instance from the propagation data.
     * @param data Propagation data used for ray computation.
     */
    public PathFinder(Scene data) {
        this.data = data;
        this.threadCount = Runtime.getRuntime().availableProcessors();
        this.progressVisitor = new EmptyProgressVisitor();
    }

    /**
     * Computation stacks and timing are collected by this class in order
     * to profile the execution of the simulation
     * @return Instance of ProfilerThread or null
     */
    public ProfilerThread getProfilerThread() {
        return profilerThread;
    }

    /**
     * Computation stacks and timing are collected by this class in order
     * to profile the execution of the simulation.
     * @param profilerThread Instance of ProfilerThread
     */
    public void setProfilerThread(ProfilerThread profilerThread) {
        this.profilerThread = profilerThread;
    }

    /**
     * Sets the number of thread to use.
     * @param threadCount Number of thread.
     */
    public void setThreadCount(int threadCount) {
        this.threadCount = threadCount;
    }

    /**
     * Run computation and store the results in the given output.
     * @param computeRaysOut Result output.
     */
    public void run(CutPlaneVisitorFactory computeRaysOut) {
        List<Future<Boolean>> tasks;
        try (ThreadPool threadManager = new ThreadPool(threadCount, threadCount + 1, Long.MAX_VALUE, TimeUnit.SECONDS)) {
            // Create the list of receivers index to compute
            ConcurrentLinkedDeque<Integer> receiverQueue = IntStream.range(0, data.receivers.size()).boxed().collect(Collectors.toCollection(ConcurrentLinkedDeque::new));
            //Launch execution of computation by batch
            tasks = new ArrayList<>();
            ProgressVisitor cellProgress = progressVisitor == null ? new EmptyProgressVisitor() : progressVisitor.subProcess(data.receivers.size());
            for (int threadId = 0; threadId < threadCount; threadId++) {
                //Break if the progress visitor is canceled
                if (cellProgress.isCanceled()) {
                    break;
                }
                ThreadPathFinder batchThread = new ThreadPathFinder(receiverQueue,
                        this, cellProgress, computeRaysOut.subProcess(cellProgress), data);
                if (threadCount != 1) {
                    tasks.add(threadManager.submitBlocking(batchThread));
                } else {
                    try {
                        batchThread.call();
                    } catch (Exception e) {
                        throw new RuntimeException(e);
                    }
                }
            }
            //Once the execution ends, shutdown the thread manager and await termination
            threadManager.shutdown();
            try {
                if (!threadManager.awaitTermination(Long.MAX_VALUE, TimeUnit.MILLISECONDS)) {
                    LOGGER.warn("Timeout elapsed before termination.");
                }
            } catch (InterruptedException ex) {
                LOGGER.error(ex.getLocalizedMessage(), ex);
            }
        }
        // Must raise an exception if one the thread raised an exception
        for (Future<Boolean> task : tasks) {
            try {
                task.get();
            } catch (InterruptedException | ExecutionException e) {
                throw new RuntimeException(e);
            }
        }
    }

    /**
     * Compute the rays to the given receiver.
     * @param receiverPointInfo     Receiver point.
     * @param dataOut Computation output.
     * @param visitor Progress visitor used for cancellation and progression managing.
     */
    public void computeRaysAtPosition(ReceiverPointInfo receiverPointInfo, CutPlaneVisitor dataOut, ProgressVisitor visitor) {

        if(data.profileBuilder.hasDem()) {
            // Check if the receiver has been positioned below the ground
            double zGround = data.profileBuilder.getZGround(receiverPointInfo.position);
            if (zGround > receiverPointInfo.position.z) {
                LOGGER.warn("The receiver located at {} is below the ground level ({} m) and has been ignored",
                        new WKTWriter(3).write(GEOMETRY_FACTORY.createPoint(receiverPointInfo.position)), zGround);
                return;
            }
        }

        long start = 0;
        if(profilerThread != null) {
            start = System.nanoTime();
        }

        MirrorReceiversCompute receiverMirrorIndex = null;

        long reflectionPreprocessTime = 0;

        long startSourceCollect = 0;
        if(profilerThread != null) {
            startSourceCollect = System.nanoTime();
        }
        //Compute the source search area
        double searchSourceDistance = data.maxSrcDist;
        Envelope receiverSourceRegion = new Envelope(receiverPointInfo.getCoordinates());
        receiverSourceRegion.expandBy(searchSourceDistance);

        Iterator<Integer> regionSourcesLst = data.sourcesIndex.query(receiverSourceRegion);
        List<SourcePointInfo> sourceList = new ArrayList<>();
        //Already processed Raw source (line and/or points)
        HashSet<Integer> processedLineSources = new HashSet<>();
        PreparedGeometry propagationCircle = PreparedGeometryFactory.prepare(
                new GeometryFactory().createPoint(receiverPointInfo.getCoordinates())
                        .buffer(data.maxSrcDist, BufferParameters.DEFAULT_QUADRANT_SEGMENTS * 2));

        while (regionSourcesLst.hasNext()) {
            Integer srcIndex = regionSourcesLst.next();
            if (!processedLineSources.contains(srcIndex)) {
                processedLineSources.add(srcIndex);
                Geometry source = data.sourceGeometries.get(srcIndex);
                if (source instanceof Point) {
                    Coordinate ptpos = source.getCoordinate();
                    if (ptpos.distance(receiverPointInfo.getCoordinates()) < data.maxSrcDist) {
                        Orientation orientation = null;
                        if(data.sourcesPk.size() > srcIndex) {
                            orientation = data.sourceOrientation.get(data.sourcesPk.get(srcIndex));
                        }
                        if(orientation == null) {
                            orientation = new Orientation(0,0, 0);
                        }
                        long sourcePk = srcIndex;
                        if(srcIndex < data.sourcesPk.size()) {
                            sourcePk = data.sourcesPk.get(srcIndex);
                        }
                        sourceList.add(new SourcePointInfo(srcIndex, sourcePk, ptpos, 1., orientation));
                    }
                } else if(source instanceof MultiLineString || source instanceof LineString) {
                    if(propagationCircle.containsProperly(source)) {
                        // The line source does not touch the boundary of the propagation circle polygon
                        // so it is useless to run an intersection
                        addLineSource(source, receiverPointInfo.getCoordinates(), srcIndex, sourceList);
                    } else {
                        // Split the source into individual segments before clipping: intersecting the whole
                        // (Multi)LineString at once would merge overlapping or retraced legs, losing the
                        // direction and repeated coverage of each leg inside the propagation circle.
                        clipLineSourceToPropagationDistance(source, propagationCircle.getGeometry(),
                                receiverPointInfo.getCoordinates(), srcIndex, sourceList);
                    }
                } else {
                    throw new IllegalArgumentException(
                            String.format("Sound source %s geometry are not supported", source.getGeometryType()));
                }
            }
        }
        // Sort sources by power contribution descending
        sourceList.sort(Comparator.comparingDouble(o -> receiverPointInfo.position.distance3D(o.position)));

        // Provides full sources points list to output data in order to do preprocessing step to evaluate
        // the maximum expected power at receivers level
        dataOut.startReceiver(receiverPointInfo, sourceList);


        long sourceCollectTime = 0;
        if(profilerThread != null) {
            sourceCollectTime = TimeUnit.MILLISECONDS.convert(System.nanoTime() - startSourceCollect, TimeUnit.NANOSECONDS);
        }

        // Build the receiver images index after the source collection, so the (expensive)
        // construction is skipped for the receivers without any source in range
        if(data.reflexionOrder > 0 && !sourceList.isEmpty()) {
            long startReflectionPreprocess = 0;
            if(profilerThread != null) {
                startReflectionPreprocess = System.nanoTime();
            }
            Envelope receiverPropagationEnvelope = new Envelope(receiverPointInfo.getCoordinates());
            receiverPropagationEnvelope.expandBy(data.maxSrcDist);
            List<Wall> buildWalls = getReflectionWalls(receiverPointInfo.getCoordinates(), sourceList,
                    receiverPropagationEnvelope);
            receiverMirrorIndex = new MirrorReceiversCompute(buildWalls, receiverPointInfo.position, data.reflexionOrder,
                    data.maxSrcDist, data.maxRefDist, data.mirrorReceiverCapacity);
            if(profilerThread != null) {
                reflectionPreprocessTime = TimeUnit.MILLISECONDS.convert(System.nanoTime() - startReflectionPreprocess,
                        TimeUnit.NANOSECONDS);
            }
        }

        AtomicInteger processedSources = new AtomicInteger(0);
        // For each Pt Source - Pt Receiver
        for (SourcePointInfo sourcePointInfo : sourceList) {
            CutPlaneVisitor.PathSearchStrategy strategy = rcvSrcPropagation(sourcePointInfo, receiverPointInfo, dataOut, receiverMirrorIndex);
            processedSources.addAndGet(1);
            // If the delta between already received power and maximal potential power received is inferior to data.maximumError
            if ((visitor != null && visitor.isCanceled()) ||
                    strategy.equals(CutPlaneVisitor.PathSearchStrategy.SKIP_RECEIVER) ||
                    strategy.equals(CutPlaneVisitor.PathSearchStrategy.PROCESS_SOURCE_BUT_SKIP_RECEIVER)) {
                break; //Stop looking for more rays
            }
        }

        if(profilerThread != null &&
                profilerThread.getMetric(ReceiverStatsMetric.class) != null) {
            ReceiverStatsMetric receiverStatsMetric = profilerThread.getMetric(ReceiverStatsMetric.class);
            receiverStatsMetric.onReceiverCutProfiles(receiverPointInfo.getId(), sourceList.size(), processedSources.get());
            // Save computation time for this receiver
            receiverStatsMetric.onEndComputation(new ReceiverStatsMetric.ReceiverComputationTime(receiverPointInfo.receiverIndex,
                    (int) TimeUnit.MILLISECONDS.convert(System.nanoTime() - start, TimeUnit.NANOSECONDS),
                    (int) reflectionPreprocessTime, (int) sourceCollectTime));
        }

        // No more rays for this receiver
        dataOut.finalizeReceiver(receiverPointInfo);
    }

    /**
     * A wall can only reflect if it is closer than maxRefDist to a source-receiver segment
     * (see MirrorReceiversCompute.findCloseMirrorReceivers). All these segments are inside the convex hull of the
     * receiver and of the sources, so the walls farther than maxRefDist from this hull are not returned.
     * @param receiver Receiver position
     * @param sources Sources in range of the receiver
     * @param receiverPropagationEnvelope Receiver position expanded by the maximum propagation distance
     * @return Walls that can create a reflection path between the receiver and the sources
     */
    private List<Wall> getReflectionWalls(Coordinate receiver, List<SourcePointInfo> sources,
                                          Envelope receiverPropagationEnvelope) {
        Coordinate[] hullPoints = new Coordinate[sources.size() + 1];
        hullPoints[0] = receiver;
        for (int i = 0; i < sources.size(); i++) {
            hullPoints[i + 1] = sources.get(i).position;
        }
        Geometry hull = new ConvexHull(hullPoints, GEOMETRY_FACTORY).getConvexHull();
        Envelope wallsEnvelope = hull.getEnvelopeInternal();
        wallsEnvelope.expandBy(data.maxRefDist);
        List<Wall> walls = new ArrayList<>();
        for (Wall wall : data.profileBuilder.getWallsIn(wallsEnvelope.intersection(receiverPropagationEnvelope))) {
            // epsilon: keep the walls at exactly maxRefDist despite rounding differences with the distance test
            if (hull.isWithinDistance(wall.getLineSegment().toGeometry(GEOMETRY_FACTORY), data.maxRefDist + epsilon)) {
                walls.add(wall);
            }
        }
        return walls;
    }

    /**
     * Calculation of the propagation between the given source and receiver. The result is registered in the given
     * output.
     * @param src     Source point.
     * @param rcv     Receiver point.
     * @param dataOut Output.
     * @return Continue or not looking for propagation paths
     */
    private CutPlaneVisitor.PathSearchStrategy rcvSrcPropagation(SourcePointInfo src,
                                                                 ReceiverPointInfo rcv,
                                                                 CutPlaneVisitor dataOut,
                                                                 MirrorReceiversCompute receiverMirrorIndex) {
        CutPlaneVisitor.PathSearchStrategy strategy = CutPlaneVisitor.PathSearchStrategy.CONTINUE;
        double propaDistance = src.getCoord().distance(rcv.getCoordinates());
        if (propaDistance < data.maxSrcDist) {
            // Process direct : horizontal and vertical diff
            strategy = directPath(src, rcv, data.computeVerticalDiffraction,
                    data.computeHorizontalDiffraction, dataOut);
            if(strategy.equals(CutPlaneVisitor.PathSearchStrategy.SKIP_SOURCE) ||
                    strategy.equals(CutPlaneVisitor.PathSearchStrategy.SKIP_RECEIVER)) {
                return strategy;
            }
            // Process reflection
            if (data.reflexionOrder > 0) {
                strategy = computeReflexion(rcv, src, receiverMirrorIndex, dataOut, strategy);
            }
        }
        return strategy;
    }

    /**
     * Direct Path computation.
     * @param src Source point coordinate.
     * @param rcv Receiver point coordinate.
     * @param verticalDiffraction Enable vertical diffraction
     * @param horizontalDiffraction Enable horizontal diffraction
     * @return Calculated propagation paths.
     */
    public CutPlaneVisitor.PathSearchStrategy directPath(SourcePointInfo src, ReceiverPointInfo rcv,
                                                         boolean verticalDiffraction, boolean horizontalDiffraction,
                                                         CutPlaneVisitor dataOut) {

        CutPlaneVisitor.PathSearchStrategy strategy = CutPlaneVisitor.PathSearchStrategy.CONTINUE;

        CutProfile cutProfile = data.profileBuilder.getProfile(src.position, rcv.position, data.defaultGroundAttenuation, !verticalDiffraction);
        if(cutProfile.getSource() != null) {
            cutProfile.getSource().id = src.getSourceIndex();
            cutProfile.getSource().li = src.li;
            cutProfile.getSource().orientation = src.getOrientation();
            if(src.sourceIndex >= 0 && src.sourceIndex < data.sourcesPk.size()) {
                cutProfile.getSource().sourcePk = data.sourcesPk.get(src.getSourceIndex());
            }
        }

        if(cutProfile.getReceiver() != null) {
            cutProfile.getReceiver().id = rcv.getId();
            cutProfile.getReceiver().receiverPk = rcv.receiverPk;
        }


        if(verticalDiffraction || cutProfile.isFreeField()) {
            strategy = dataOut.onNewCutPlane(cutProfile);
            if(strategy.equals(CutPlaneVisitor.PathSearchStrategy.SKIP_SOURCE) ||
                    strategy.equals(CutPlaneVisitor.PathSearchStrategy.SKIP_RECEIVER)) {
                return strategy;
            }
        }

        // do horizontal plane diffraction only if buildings block the direct ray and the terrain does not
        // ISO/TR 17534-4:2020
        // "As a general principle, lateral diffraction is considered only if the direct line of sight
        // between source and receiver is blocked and does not penetrate the terrain profile.
        // In addition, the source must not be a mirror source due to reflection"
        if (horizontalDiffraction && cutProfile.hasBuildingIntersection && !cutProfile.hasTopographyIntersection) {
            for(boolean curved : new boolean[]{false, true}) {
                for(PathFinder.ComputationSide side : PathFinder.ComputationSide.values()) {
                    CutProfile cutProfileSide = computeVEdgeDiffraction(rcv, src, data, side, curved);
                    if (cutProfileSide != null) {
                        CutPlaneVisitor.PathSearchStrategy pathStrategy = dataOut.onNewCutPlane(cutProfileSide);
                        // A path returning CONTINUE must not cancel a stop requested by a previous path of this source
                        if(!pathStrategy.equals(CutPlaneVisitor.PathSearchStrategy.CONTINUE)) {
                            strategy = pathStrategy;
                        }
                        if(strategy.equals(CutPlaneVisitor.PathSearchStrategy.SKIP_SOURCE) ||
                                strategy.equals(CutPlaneVisitor.PathSearchStrategy.SKIP_RECEIVER)) {
                            return strategy;
                        }
                    }
                }
            }
        }

        return strategy;
    }

    /**
     * Compute horizontal diffraction (diffraction of vertical edge.)
     * @param rcv Receiver coordinates.
     * @param src Source coordinates.
     * @param data     Propagation data.
     * @param side     Side to compute. From Source to receiver coordinates
     * @return The propagation path of the horizontal diffraction.
     */
    public CutProfile computeVEdgeDiffraction(ReceiverPointInfo rcv, SourcePointInfo src,
                                              Scene data, ComputationSide side, boolean curved) {

        List<Coordinate> coordinates = computeSideHull(side == LEFT, new Coordinate(src.position),
                new Coordinate(rcv.position), curved);

        List<CutPoint> cutPoints = new ArrayList<>();

        if(coordinates.size() > 2) {
            // Fetch vertical profile between each point of the diffraction path
            for(int i=0; i<coordinates.size()-1; i++) {
                CutProfile profile = data.profileBuilder.getProfile(coordinates.get(i), coordinates.get(i+1), data.defaultGroundAttenuation,
                        false);

                // Push new plane (except duplicate points for intermediate segments)
                if( i > 0 ) {
                    // update first point as it is not source but diffraction point
                    cutPoints.add(new CutPointVEdgeDiffraction(profile.getSource()));
                } else {
                    profile.getSource().id = src.sourceIndex;
                    cutPoints.add(profile.getSource());
                }
                cutPoints.addAll(profile.cutPoints.subList(1, profile.cutPoints.size() - 1));
                if(i+1 == coordinates.size() - 1) {
                    // we keep the last point as it is really the receiver
                    profile.getReceiver().id = rcv.receiverIndex;
                    cutPoints.add(profile.getReceiver());
                }
            }
            CutProfile mainProfile = resetSourceReceiverAttributes(rcv, src, data, cutPoints);
            mainProfile.setCurvedPath(curved);
            mainProfile.setProfileType(side == LEFT ? CutProfile.PROFILE_TYPE.LEFT : CutProfile.PROFILE_TYPE.RIGHT);
            return mainProfile;
        }
        return null;
    }

    /**
     * Recover lost attributes of source and receiver that were lost when creating intermediate profiles
     * @param rcv Receiver information
     * @param src Source information
     * @param data Propagation data
     * @param cutPoints Cut points of the full profile
     */
    private CutProfile resetSourceReceiverAttributes(ReceiverPointInfo rcv, SourcePointInfo src, Scene data, List<CutPoint> cutPoints) {
        CutProfile mainProfile = new CutProfile((CutPointSource) cutPoints.getFirst(),
                (CutPointReceiver) cutPoints.getLast());
        mainProfile.insertCutPoint(false,
                cutPoints.subList(1, cutPoints.size() - 1).toArray(CutPoint[]::new));

        mainProfile.getReceiver().id = rcv.receiverIndex;
        mainProfile.getReceiver().receiverPk = rcv.receiverPk;
        mainProfile.getSource().id = src.sourceIndex;
        if(src.sourceIndex >= 0 && src.sourceIndex < data.sourcesPk.size()) {
            mainProfile.getSource().sourcePk = data.sourcesPk.get(src.sourceIndex);
        }

        mainProfile.getSource().orientation = src.orientation;
        mainProfile.getSource().li = src.li;

        return mainProfile;
    }


    /**
     * Compute Side Hull
     * Create a line between p1 and p2. Find the first intersection of this line with a building then create a ConvexHull
     * with the points of buildings in intersection. While there is an intersection add more points to the convex hull.
     * The side diffraction path is found when there is no more intersection.
     *
     * @param left If true return the path on the left side between p1 and p2; else on the right side
     * @param p1   First point
     * @param p2   Second point
     * @return Intersection points between the plane formed by p1 and p2 and the buildings walls
     */
    public List<Coordinate> computeSideHull(boolean left, Coordinate p1, Coordinate p2) {
        return computeSideHull(left, p1, p2, false);
    }

    /**
     * Compute Side Hull
     * Create a line between p1 and p2. Find the first intersection of this line with a building then create a ConvexHull
     * with the points of buildings in intersection. While there is an intersection add more points to the convex hull.
     * The side diffraction path is found when there is no more intersection.
     *
     * @param left If true return the path on the left side between p1 and p2; else on the right side
     * @param p1   First point
     * @param p2   Second point
     * @param curved Used the curved coordinate system between p1 and p2 (favourable conditions in CNOSSOS)
     * @return Intersection points between the plane formed by p1 and p2 and the buildings walls
     */
    public List<Coordinate> computeSideHull(boolean left, Coordinate p1, Coordinate p2, boolean curved) {
        if (p1.equals(p2)) {
            return new ArrayList<>();
        }

        // Intersection test cache

        List<Coordinate> input = new ArrayList<>();

        Coordinate[] coordinates;
        int indexp1;
        int indexp2;

        input.add(p1);
        input.add(p2);

        Plane cutPlane = computeZeroRadPlane(p1, p2);

        BuildingIntersectionPathVisitor buildingIntersectionPathVisitor = new BuildingIntersectionPathVisitor(p1, p2, left,
                data.profileBuilder, input, cutPlane);

        // The roof vertices of buildings will be moved downward if the curved coordinate system is used
        // This will return the altered cut plane intersection coordinates, so the coordinate must be restored before returning it
        buildingIntersectionPathVisitor.setCurved(curved);

        data.profileBuilder.getWallsOnPath(p1, p2, buildingIntersectionPathVisitor);

        ConvexHull convexHull = new ConvexHull(input.toArray(new Coordinate[0]), GEOMETRY_FACTORY);
        Geometry convexhull = convexHull.getConvexHull();

        coordinates = convexhull.getCoordinates();
        // for the length we do not count the return ray from receiver to source (closed polygon here)

        input.clear();
        input.addAll(Arrays.asList(coordinates));

        indexp1 = -1;
        for (int i = 0; i < coordinates.length - 1; i++) {
            if (coordinates[i].equals(p1)) {
                indexp1 = i;
                break;
            }
        }
        if (indexp1 == -1) {
            // P1 does not belong to convex vertices, cannot compute diffraction
            // TODO handle concave path
            return new ArrayList<>();
        }
        // Transform array to set p1 at index=0
        Coordinate[] coordinatesShifted = new Coordinate[coordinates.length];
        // Copy from P1 to end in beginning of new array
        int len = (coordinates.length - 1) - indexp1;
        System.arraycopy(coordinates, indexp1, coordinatesShifted, 0, len);
        // Copy from 0 to P1 in the end of array
        System.arraycopy(coordinates, 0, coordinatesShifted, len, coordinates.length - len - 1);
        coordinatesShifted[coordinatesShifted.length - 1] = coordinatesShifted[0];
        coordinates = coordinatesShifted;
        indexp1 = 0;
        indexp2 = -1;
        for (int i = 1; i < coordinates.length - 1; i++) {
            if (coordinates[i].equals(p2)) {
                indexp2 = i;
                break;
            }
        }
        if (indexp2 == -1) {
            // P2 does not belong to convex vertices, cannot compute diffraction
            // TODO handle concave path
            return new ArrayList<>();
        }

        // restore coordinates order from source to receiver
        Coordinate[] output;
        if (left) {
            output = Arrays.copyOfRange(coordinates, indexp1, indexp2 + 1);
        } else {
            output = Arrays.copyOfRange(coordinates, indexp2, coordinates.length);
            // reverse output
            CoordinateArrays.reverse(output);
        }

        double convexHullLength = Length.ofLine(CoordinateArraySequenceFactory.instance().create( output ) );
        if (convexHullLength / p1.distance(p2) > MAX_RATIO_HULL_DIRECT_PATH ||
                convexHullLength >= data.maxSrcDist) {
            return new ArrayList<>();
        } else {
            return Arrays.asList(output);
        }
    }

    /**
     * Compute the cutting plane with zero radian angle between the segment p0 and p1 (no pivot).
     * The plane normal is upward.
     */
    public static Plane computeZeroRadPlane(Coordinate p0, Coordinate p1) {
        org.apache.commons.math3.geometry.euclidean.threed.Vector3D s = new org.apache.commons.math3.geometry.euclidean.threed.Vector3D(p0.x, p0.y, p0.z);
        org.apache.commons.math3.geometry.euclidean.threed.Vector3D r = new org.apache.commons.math3.geometry.euclidean.threed.Vector3D(p1.x, p1.y, p1.z);
        double angle = atan2(p1.y - p0.y, p1.x - p0.x);
        // Compute sPrime, the third point of the plane that is at -PI/2 with SR vector
        org.apache.commons.math3.geometry.euclidean.threed.Vector3D rPrime = s.add(new org.apache.commons.math3.geometry.euclidean.threed.Vector3D(cos(angle - PI / 2), sin(angle - PI / 2), 0));
        Plane p = new Plane(r, s, rPrime, 1e-6);
        // Normal of the cut plane should be upward
        if (p.getNormal().getZ() < 0) {
            p.revertSelf();
        }
        return p;
    }

    /**
     * Remove points that are left or right of the provided segment
     * @param sr Source receiver segment
     * @param left Side to keep
     * @param segmentsCoordinates Roof points
     * @return Only points of the requested side
     */
    public static List<Coordinate> filterPointsBySide(LineSegment sr, boolean left,
                                                      List<Coordinate> segmentsCoordinates) {
        List<Coordinate> keptSegments = new ArrayList<>(segmentsCoordinates.size());
        for(Coordinate vertex : segmentsCoordinates) {
            int orientationIndex = sr.orientationIndex(vertex);
            if((orientationIndex == 1 && left) || (orientationIndex == -1 && !left)) {
                keptSegments.add(vertex);
            }
        }
        return keptSegments;
    }

    /**
     *
     * @param plane 3D plane with position and normal vector
     * @param roofPts Top altitude coordinates that create segments of verticals walls, these walls will be cut by
     *               the plane.
     * @return Remaining segments coordinates after the plane cutting
     */
    public static List<Coordinate> cutRoofPointsWithPlane(Plane plane, List<Coordinate> roofPts) {
        List<Coordinate> polyCut = new ArrayList<>(roofPts.size());
        double lastOffset = 0;
        Coordinate cPrev = null;
        for (Coordinate cCur : roofPts) {
            double offset = plane.getOffset(coordinateToVector(cCur));
            if (cPrev != null && ((offset >= 0 && lastOffset < 0) || (offset < 0 && lastOffset >= 0))) {
                // Interpolate vector
                org.apache.commons.math3.geometry.euclidean.threed.Vector3D i = plane.intersection(new Line(coordinateToVector(cPrev), coordinateToVector(cCur), epsilon));
                polyCut.add(new Coordinate(i.getX(), i.getY(), i.getZ()));
            }
            if (offset >= 0) {
                org.apache.commons.math3.geometry.euclidean.threed.Vector3D i = plane.intersection(new Line(new org.apache.commons.math3.geometry.euclidean.threed.Vector3D(cCur.x, cCur.y, Double.MIN_VALUE), coordinateToVector(cCur), epsilon));
                if (i != null) polyCut.add(new Coordinate(i.getX(), i.getY(), i.getZ()));
            }
            lastOffset = offset;
            cPrev = cCur;
        }
        return polyCut;
    }

    /**
     *
     * @param p coordinate
     * @return the three dimensions vector of p
     */
    public static org.apache.commons.math3.geometry.euclidean.threed.Vector3D coordinateToVector(Coordinate p) {
        return new org.apache.commons.math3.geometry.euclidean.threed.Vector3D(p.x, p.y, p.z);
    }

    /**
     * Add points to the main profile, the last point is before the reflection on the wall
     * @param sourceOrReceiverPoint The point location recognised as a reflection point (currently is categorized as source or receiver)
     * @param mainProfileCutPoints The profile to add reflection point
     * @param mirrorReceiver Associated mirror receiver
     */
    private void insertReflectionPointAttributes(CutPoint sourceOrReceiverPoint, List<CutPoint> mainProfileCutPoints, MirrorReceiver mirrorReceiver) {
        CutPointReflection reflectionPoint = new CutPointReflection(sourceOrReceiverPoint,
                mirrorReceiver.getWall().getLineSegment(), mirrorReceiver.getWall().getAlphas());
        if(mirrorReceiver.wall.primaryKey >= 0) {
            reflectionPoint.wallPk = mirrorReceiver.wall.primaryKey;
        }
        mainProfileCutPoints.add(reflectionPoint);
    }


    /**
     *
     * @param rcv Receiver data
     * @param src Source data
     * @param receiverMirrorIndex Reflection information
     * @param dataOut Where to push cut profile
     * @return Skip or continue looking for vertical cut
     */
    public CutPlaneVisitor.PathSearchStrategy computeReflexion(ReceiverPointInfo rcv,
                                                               SourcePointInfo src,
                                                               MirrorReceiversCompute receiverMirrorIndex,
                                                               CutPlaneVisitor dataOut, CutPlaneVisitor.PathSearchStrategy initialStrategy) {
        CutPlaneVisitor.PathSearchStrategy strategy = initialStrategy;
        // Compute receiver mirror
        LineIntersector linters = new RobustLineIntersector();
        //Keep only building walls which are not too far.
        List<MirrorReceiver> mirrorResults = receiverMirrorIndex.findCloseMirrorReceivers(src.position);

        for (MirrorReceiver receiverReflection : mirrorResults) {
            Wall seg = receiverReflection.getWall();
            List<MirrorReceiver> rayPath = new ArrayList<>();
            // Set to true only when the full chain of reflections has a reflection point,
            // the loop below stops early on degenerate geometry (for example when the source
            // lies exactly on the wall, the reflection point is the source itself)
            boolean completeReflectionChain = false;
            MirrorReceiver receiverReflectionCursor = receiverReflection;
            // Test whether intersection point is on the wall
            // segment or not
            Coordinate destinationPt = new Coordinate(src.position);

            linters.computeIntersection(seg.line.p0, seg.line.p1,
                    receiverReflection.getReceiverPos(),
                    destinationPt);
            while (linters.hasIntersection()) {
                // There are a probable reflection point on the segment
                Coordinate reflectionPt = new Coordinate(
                        linters.getIntersection(0));
                if (reflectionPt.equals(destinationPt)) {
                    break;
                }
                Coordinate vec_epsilon = new Coordinate(
                        reflectionPt.x - destinationPt.x,
                        reflectionPt.y - destinationPt.y);
                double length = vec_epsilon
                        .distance(new Coordinate(0., 0., 0.));
                // Normalize vector
                vec_epsilon.x /= length;
                vec_epsilon.y /= length;
                // Multiply by epsilon in meter
                vec_epsilon.x *= NAVIGATION_POINT_DISTANCE_FROM_WALLS;
                vec_epsilon.y *= NAVIGATION_POINT_DISTANCE_FROM_WALLS;
                // Translate reflection pt by epsilon to get outside
                // the wall
                reflectionPt.x -= vec_epsilon.x;
                reflectionPt.y -= vec_epsilon.y;
                // Compute Z interpolation
                reflectionPt.setOrdinate(Coordinate.Z, Vertex.interpolateZ(linters.getIntersection(0),
                        receiverReflectionCursor.getReceiverPos(), destinationPt));
                MirrorReceiver reflResult = new MirrorReceiver(receiverReflectionCursor);
                reflResult.setReflectionPosition(reflectionPt);
                rayPath.add(reflResult);
                if (receiverReflectionCursor
                        .getParentMirror() == null) { // Direct to the receiver
                    completeReflectionChain = true;
                    break; // That was the last reflection
                } else {
                    // There is another reflection
                    destinationPt.setCoordinate(reflectionPt);
                    // Move reflection information cursor to a
                    // reflection closer
                    receiverReflectionCursor = receiverReflectionCursor.getParentMirror();
                    // Update intersection data
                    seg = receiverReflectionCursor.getWall();
                    linters.computeIntersection(seg.line.p0, seg.line.p1,
                            receiverReflectionCursor
                                    .getReceiverPos(),
                            destinationPt
                    );
                }
            }
            if (!completeReflectionChain) {
                // The reflection chain could not be completed, ignore this image receiver
                LOGGER.debug("Ignoring incomplete reflection chain for source {} receiver {} on wall {} ({} reflection point(s) resolved)",
                        src.position, rcv.position, seg.primaryKey, rayPath.size());
                continue;
            }
            // Compute direct path between source and first reflection point, add profile to the data
            CutProfile segmentCutProfile = data.profileBuilder.getProfile(src.position, rayPath.get(0).getReflectionPosition(),
                    data.defaultGroundAttenuation, !data.computeVerticalDiffraction);
            if(!segmentCutProfile.isFreeField() && !data.computeVerticalDiffraction) {
                // (maybe there is a blocking building/dem, and we disabled diffraction)
                continue;
            }

            // Add points to the main profile, remove the last point, or it will be duplicated later
            List<CutPoint> mainProfileCutPoints = new ArrayList<>(
                    segmentCutProfile.cutPoints.subList(0, segmentCutProfile.cutPoints.size() - 1));

            // Add intermediate reflections
            boolean validReflection = true;
            for (int idPt = 0; idPt < rayPath.size() - 1; idPt++) {
                MirrorReceiver firstPoint = rayPath.get(idPt);
                MirrorReceiver secondPoint = rayPath.get(idPt + 1);
                segmentCutProfile = data.profileBuilder.getProfile(firstPoint.getReflectionPosition(),
                        secondPoint.getReflectionPosition(), data.defaultGroundAttenuation, !data.computeVerticalDiffraction);
                if(!segmentCutProfile.isFreeField() && !data.computeVerticalDiffraction) {
                    // (maybe there is a blocking building/dem, and we disabled diffraction)
                    validReflection = false;
                    break;
                }
                insertReflectionPointAttributes(segmentCutProfile.cutPoints.get(0), mainProfileCutPoints, firstPoint);

                mainProfileCutPoints.addAll(segmentCutProfile.cutPoints.subList(1, segmentCutProfile.cutPoints.size() - 1));
            }
            if(!validReflection) {
                continue;
            }
            // Compute direct path between receiver and last reflection point, add profile to the data
            segmentCutProfile = data.profileBuilder.getProfile(rayPath.get(rayPath.size() - 1).getReflectionPosition(),
                    rcv.position, data.defaultGroundAttenuation, !data.computeVerticalDiffraction);
            if(!segmentCutProfile.isFreeField() && !data.computeVerticalDiffraction) {
                // (maybe there is a blocking building/dem, and we disabled diffraction)
                continue;
            }
            insertReflectionPointAttributes(segmentCutProfile.cutPoints.get(0), mainProfileCutPoints, rayPath.get(rayPath.size() - 1));
            mainProfileCutPoints.addAll(segmentCutProfile.cutPoints.subList(1, segmentCutProfile.cutPoints.size()));

            // A valid propagation path as been found (without looking at occlusion)
            CutProfile cutProfileReflexion = resetSourceReceiverAttributes(rcv, src, data, mainProfileCutPoints);
            cutProfileReflexion.setProfileType(CutProfile.PROFILE_TYPE.REFLECTION);

            CutPlaneVisitor.PathSearchStrategy pathStrategy = dataOut.onNewCutPlane(cutProfileReflexion);
            // A path returning CONTINUE must not cancel a stop requested by a previous path of this source
            if(!pathStrategy.equals(CutPlaneVisitor.PathSearchStrategy.CONTINUE)) {
                strategy = pathStrategy;
            }
            if(strategy.equals(CutPlaneVisitor.PathSearchStrategy.SKIP_SOURCE) ||
                    strategy.equals(CutPlaneVisitor.PathSearchStrategy.SKIP_RECEIVER)) {
                return strategy;
            }
        }
        return strategy;
    }

    /**
     * @param geom Geometry
     * @param segmentSizeConstraint Maximal distance between points
     * @return Fixed distance between points
     * @param pts computed points
     */
    public static double splitLineStringIntoPoints(LineString geom, double segmentSizeConstraint,
                                                   List<Coordinate> pts) {
        return splitLineStringIntoPoints(geom, segmentSizeConstraint, pts, new ArrayList<>());
    }

    /**
     * @param geom Geometry
     * @param segmentSizeConstraint Maximal distance between points
     * @return Fixed distance between points
     * @param pts computed points
     * @param ptsSegment index of the geometry segment each computed point lies on
     */
    public static double splitLineStringIntoPoints(LineString geom, double segmentSizeConstraint,
                                                   List<Coordinate> pts, List<Integer> ptsSegment) {
        // If the linear sound source length is inferior to half the distance between the nearest point of the sound
        // source and the receiver then it can be modelled as a single point source
        double geomLength = geom.getLength();
        if (geomLength < segmentSizeConstraint) {
            // Return mid point
            Coordinate[] points = geom.getCoordinates();
            double segmentLength = 0;
            final double targetSegmentSize = geomLength / 2.0; // take middle point
            for (int i = 0; i < points.length - 1; i++) {
                Coordinate a = points[i];
                final Coordinate b = points[i + 1];
                double length = a.distance3D(b);
                if(Double.isNaN(length)) {
                    length = a.distance(b);
                }
                if (length + segmentLength > targetSegmentSize) {
                    double segmentLengthFraction = (targetSegmentSize - segmentLength) / length;
                    Coordinate midPoint = new Coordinate(a.x + segmentLengthFraction * (b.x - a.x),
                            a.y + segmentLengthFraction * (b.y - a.y),
                            a.z + segmentLengthFraction * (b.z - a.z));
                    pts.add(midPoint);
                    ptsSegment.add(i);
                    break;
                }
                segmentLength += length;
            }
            return geom.getLength();
        } else {
            double targetSegmentSize = Math.max(1, geomLength / ceil(geomLength / segmentSizeConstraint));
            Coordinate[] points = geom.getCoordinates();
            double segmentLength = 0.;

            // Mid point of segmented line source
            Coordinate midPoint = null;
            int midPointSegment = 0;
            for (int i = 0; i < points.length - 1; i++) {
                Coordinate a = points[i];
                final Coordinate b = points[i + 1];
                double length = a.distance3D(b);
                if (isNaN(length)) {
                    length = a.distance(b);
                }
                while (length + segmentLength > targetSegmentSize) {
                    double segmentLengthFraction = (targetSegmentSize - segmentLength) / length;
                    Coordinate splitPoint = new Coordinate();
                    splitPoint.x = a.x + segmentLengthFraction * (b.x - a.x);
                    splitPoint.y = a.y + segmentLengthFraction * (b.y - a.y);
                    splitPoint.z = a.z + segmentLengthFraction * (b.z - a.z);
                    if (midPoint == null && length + segmentLength > targetSegmentSize / 2) {
                        segmentLengthFraction = (targetSegmentSize / 2.0 - segmentLength) / length;
                        midPoint = new Coordinate(a.x + segmentLengthFraction * (b.x - a.x),
                                a.y + segmentLengthFraction * (b.y - a.y),
                                a.z + segmentLengthFraction * (b.z - a.z));
                        midPointSegment = i;
                    }
                    pts.add(midPoint);
                    ptsSegment.add(midPointSegment);
                    a = splitPoint;
                    length = a.distance3D(b);
                    if (isNaN(length)) {
                        length = a.distance(b);
                    }
                    segmentLength = 0;
                    midPoint = null;
                }
                if (midPoint == null && length + segmentLength > targetSegmentSize / 2) {
                    double segmentLengthFraction = (targetSegmentSize / 2.0 - segmentLength) / length;
                    midPoint = new Coordinate(a.x + segmentLengthFraction * (b.x - a.x),
                            a.y + segmentLengthFraction * (b.y - a.y),
                            a.z + segmentLengthFraction * (b.z - a.z));
                    midPointSegment = i;
                }
                segmentLength += length;
            }
            if (midPoint != null) {
                pts.add(midPoint);
                ptsSegment.add(midPointSegment);
            }
            return targetSegmentSize;
        }
    }

    /**
     * Splits a (Multi)line source that is entirely within the maximum propagation distance into point sources and adds them
     * to {@code sourceList}.
     * <p>
     * The point spacing depends on the distance between the receiver and the nearest point of the line source. Each
     * generated point source carries the emission coefficient {@code li} (computed following equation 4.1 of the
     * NMPB 2008, June 2009) representing the length of line source it stands for, and the orientation of the segment
     * it lies on.
     * @param source Source geometry, expected to be within the maximum propagation distance
     * @param receiverCoord Receiver coordinate
     * @param srcIndex Index of the source in the scene data
     * @param sourceList List of point sources the generated points are appended to
     */
    private void addLineSource(Geometry source, Coordinate receiverCoord, int srcIndex, List<SourcePointInfo> sourceList) {
        if (source instanceof LineString) {
            addLineSource((LineString) source, receiverCoord, srcIndex, sourceList);
        } else if (source instanceof GeometryCollection) {
            for (int id = 0; id < source.getNumGeometries(); id++) {
                Geometry subGeom = source.getGeometryN(id);
                if (subGeom instanceof LineString) {
                    addLineSource((LineString) subGeom, receiverCoord, srcIndex, sourceList);
                }
            }
        }
        // Intersected line geometry with propagation distance circle may produce a point, or empty geometry.
        // We can ignore it as power outside propagation distance is ignored.
        // Point of the line segment does not hold emission power as the length in the propagation circle is 0 meters
    }

    /**
     * Clips a (Multi)LineString source to the propagation circle, leg by leg, preserving each leg's direction and
     * repeated coverage.
     * <p>
     * Intersecting the whole source at once would merge overlapping or retraced legs (e.g. a road going out and back
     * on the same track) into a single line, losing the separate return leg and its opposite heading. By clipping
     * every individual segment independently, each leg keeps its own orientation and sound contribution.
     * @param source Line or multi-line source geometry
     * @param propagationCircle Circle polygon centred on the receiver with the maximum propagation distance as radius
     * @param receiverCoord Receiver coordinate
     * @param srcIndex Index of the source in the scene data
     * @param sourceList List of point sources the generated points are appended to
     */
    private void clipLineSourceToPropagationDistance(Geometry source, Geometry propagationCircle, Coordinate receiverCoord,
                                                     int srcIndex, List<SourcePointInfo> sourceList) {
        if (source instanceof LineString) {
            clipLineSourceSegments((LineString) source, propagationCircle, receiverCoord, srcIndex, sourceList);
        } else if (source instanceof MultiLineString) {
            for (int i = 0; i < source.getNumGeometries(); i++) {
                clipLineSourceSegments((LineString) source.getGeometryN(i), propagationCircle, receiverCoord, srcIndex, sourceList);
            }
        }
    }

    /**
     * Clips each segment of a line source to the propagation circle, accumulating contiguous clipped pieces into a
     * single line so overlapping or retraced legs keep their direction and repeated coverage.
     * <p>
     * A segment fully outside the circle or a piece that is not contiguous with the accumulated line forms a gap:
     * the accumulated line is flushed (turned into point sources) and a new one is started. The flushed line is
     * passed to {@link #addLineSource(LineString, Coordinate, int, List)} where it is split into point sources while
     * preserving the reversal point and the repeated coverage of the original source.
     * @param lineString Line source geometry
     * @param propagationCircle Circle polygon centred on the receiver with the maximum propagation distance as radius
     * @param receiverCoord Receiver coordinate
     * @param srcIndex Index of the source in the scene data
     * @param sourceList List of point sources the generated points are appended to
     */
    private void clipLineSourceSegments(LineString lineString, Geometry propagationCircle, Coordinate receiverCoord,
                                        int srcIndex, List<SourcePointInfo> sourceList) {
        Coordinate[] coords = lineString.getCoordinates();
        GeometryFactory factory = new GeometryFactory();
        ArrayList<Coordinate> accumulated = new ArrayList<>();
        for (int i = 0; i < coords.length - 1; i++) {
            LineString segment = factory.createLineString(new Coordinate[]{coords[i], coords[i + 1]});
            Geometry clipped = segment.intersection(propagationCircle);
            if (clipped instanceof LineString || clipped instanceof MultiLineString) {
                for (int j = 0; j < clipped.getNumGeometries(); j++) {
                    LineString piece = (LineString) clipped.getGeometryN(j);
                    Coordinate[] pieceCoords = piece.getCoordinates();
                    // ignore degenerate (empty) pieces produced by an intersection at a single point
                    if (pieceCoords.length < 2) {
                        continue;
                    }
                    if (accumulated.isEmpty()) {
                        Collections.addAll(accumulated, pieceCoords);
                    } else if (accumulated.getLast().equals2D(pieceCoords[0])) {
                        // contiguous piece: append it without duplicating the shared vertex
                        accumulated.addAll(Arrays.asList(pieceCoords).subList(1, pieceCoords.length));
                    } else {
                        // piece not contiguous with the accumulated line: flush and restart
                        addAccumulatedLine(accumulated, receiverCoord, srcIndex, sourceList);
                        Collections.addAll(accumulated, pieceCoords);
                    }
                }
            } else {
                // empty or point intersection: out-of-circle gap, flush the accumulated line
                addAccumulatedLine(accumulated, receiverCoord, srcIndex, sourceList);
            }
        }
        addAccumulatedLine(accumulated, receiverCoord, srcIndex, sourceList);
    }

    /**
     * Converts an accumulated run of clipped coordinates into point sources and clears the buffer.
     * @param accumulated Clipped coordinates forming a contiguous line within the propagation circle
     * @param receiverCoord Receiver coordinate
     * @param srcIndex Index of the source in the scene data
     * @param sourceList List of point sources the generated points are appended to
     */
    private void addAccumulatedLine(List<Coordinate> accumulated, Coordinate receiverCoord, int srcIndex,
                                    List<SourcePointInfo> sourceList) {
        if (accumulated.size() >= 2) {
            LineString line = new GeometryFactory().createLineString(accumulated.toArray(new Coordinate[0]));
            addLineSource(line, receiverCoord, srcIndex, sourceList);
        }
        accumulated.clear();
    }

    /**
     * Splits a line source that is entirely within the maximum propagation distance into point sources and adds them
     * to {@code sourceList}.
     * <p>
     * The point spacing depends on the distance between the receiver and the nearest point of the line source. Each
     * generated point source carries the emission coefficient {@code li} (computed following equation 4.1 of the
     * NMPB 2008, June 2009) representing the length of line source it stands for, and the orientation of the segment
     * it lies on.
     * @param source Line source geometry, expected to be within the maximum propagation distance
     * @param receiverCoord Receiver coordinate
     * @param srcIndex Index of the source in the scene data
     * @param sourceList List of point sources the generated points are appended to
     */
    private void addLineSource(LineString source, Coordinate receiverCoord, int srcIndex, List<SourcePointInfo> sourceList) {
        // A degenerate line (tangential intersection with the propagation circle) has no usable segment
        if (source.getNumPoints() < 2) {
            return;
        }
        ArrayList<Coordinate> pts = new ArrayList<>();
        Coordinate nearestPoint = JTSUtility.getNearestPoint(receiverCoord, source);
        double segmentSizeConstraint = max(1, receiverCoord.distance3D(nearestPoint) / this.data.lineSourceSpacingRatio);
        if (isNaN(segmentSizeConstraint)) {
            segmentSizeConstraint = max(1, receiverCoord.distance(nearestPoint) / this.data.lineSourceSpacingRatio);
        }
        ArrayList<Integer> ptsSegment = new ArrayList<>();
        double li = splitLineStringIntoPoints(source, segmentSizeConstraint, pts, ptsSegment);
        for (int ptIndex = 0; ptIndex < pts.size(); ptIndex++) {
            Coordinate pt = pts.get(ptIndex);
            if (pt.distance(receiverCoord) < data.maxSrcDist) {
                // use the orientation of the line source segment the point lies on
                int segmentIndex = ptsSegment.get(ptIndex);
                Vector3D v = lineSegmentDirection(source, segmentIndex);
                Orientation orientation;
                if(data.sourcesPk.size() > srcIndex && data.sourceOrientation.containsKey(data.sourcesPk.get(srcIndex))) {
                    // If the line source already provide an orientation then alter the line orientation
                    orientation = Orientation.fromSegmentDirection(v, data.sourceOrientation.get(data.sourcesPk.get(srcIndex)));
                } else {
                    orientation = Orientation.fromSegmentDirection(v, new Orientation(0, 0, 0));
                }
                long sourcePk = srcIndex;
                if(srcIndex < data.sourcesPk.size()) {
                    sourcePk = data.sourcesPk.get(srcIndex);
                }
                sourceList.add(new SourcePointInfo(srcIndex, sourcePk, pt, li, orientation));
            }
        }
    }

    /**
     * Direction of the line segment starting at the provided index. When the segment has a zero
     * length the closest non zero length segment is used so the heading is never arbitrary.
     * @param source Line source geometry
     * @param segmentIndex Index of the segment
     * @return Direction of the segment
     */
    static Vector3D lineSegmentDirection(LineString source, int segmentIndex) {
        int segmentCount = source.getNumPoints() - 1;
        Vector3D direction = new Vector3D(source.getCoordinateN(segmentIndex), source.getCoordinateN(segmentIndex + 1));
        if (direction.length() > 1e-9) {
            return direction;
        }
        for (int i = segmentIndex + 1; i < segmentCount; i++) {
            direction = new Vector3D(source.getCoordinateN(i), source.getCoordinateN(i + 1));
            if (direction.length() > 1e-9) {
                return direction;
            }
        }
        for (int i = segmentIndex - 1; i >= 0; i--) {
            direction = new Vector3D(source.getCoordinateN(i), source.getCoordinateN(i + 1));
            if (direction.length() > 1e-9) {
                return direction;
            }
        }
        // Fully degenerate geometry
        return new Vector3D(0, 1, 0);
    }

    public enum ComputationSide {LEFT, RIGHT}


    /**
     * Attribute of the receiver point
     */
    public static final class ReceiverPointInfo {
        public int receiverIndex;
        public long receiverPk;
        public Coordinate position;

        public ReceiverPointInfo(int receiverIndex, long receiverPk, Coordinate position) {
            this.receiverIndex = receiverIndex;
            this.receiverPk = receiverPk;
            this.position = position;
        }

        public ReceiverPointInfo(CutPointReceiver receiver) {
            this.receiverIndex = receiver.id;
            this.receiverPk = receiver.receiverPk;
            this.position = receiver.coordinate;
        }

        public Coordinate getCoordinates() {
            return position;
        }

        /**
         * @return Receiver primary key
         */
        public long getReceiverPk() {
            return receiverPk;
        }

        /**
         * @return Receiver index, related to its location in memory data arrays
         */
        public int getId() {
            return receiverIndex;
        }
    }

    /**
     * Attributes of the source point
     */
    public static final class SourcePointInfo implements Comparable<SourcePointInfo> {
        public double li = -1.0;
        public int sourceIndex = -1;
        public long sourcePk = -1;
        public Coordinate position = new Coordinate();
        public Orientation orientation = new Orientation();

        public SourcePointInfo() {
        }

        /**
         * @param sourcePrimaryKey
         * @param position
         */
        public SourcePointInfo(int sourceIndex, long sourcePrimaryKey, Coordinate position, double li,
                               Orientation orientation) {
            this.sourceIndex = sourceIndex;
            this.sourcePk = sourcePrimaryKey;
            this.position = position;
            if (isNaN(position.z)) {
                this.position = new Coordinate(position.x, position.y, 0);
            }
            this.li = li;
            this.orientation = orientation;
        }

        public SourcePointInfo(CutPointSource source) {
            this.sourceIndex = source.id;
            this.sourcePk = source.sourcePk;
            this.position = source.coordinate;
            this.li = source.li;
            this.orientation = source.orientation;
        }

        public Orientation getOrientation() {
            return orientation;
        }

        public Coordinate getCoord() {
            return position;
        }

        public int getSourceIndex() {
            return sourceIndex;
        }

        public long getSourcePk() {
            return sourcePk;
        }

        /**
         *
         * @param sourcePointInfo the object to be compared.
         * @return 1, 0 or -1
         */
        @Override
        public int compareTo(SourcePointInfo sourcePointInfo) {
            return Integer.compare(sourceIndex, sourcePointInfo.sourceIndex);
        }

        @Override
        public boolean equals(Object o) {
            if (o == null || getClass() != o.getClass()) return false;

            SourcePointInfo that = (SourcePointInfo) o;
            return sourceIndex == that.sourceIndex && position.equals(that.position);
        }

        @Override
        public int hashCode() {
            int result = sourceIndex;
            result = 31 * result + position.hashCode();
            return result;
        }
    }
}
