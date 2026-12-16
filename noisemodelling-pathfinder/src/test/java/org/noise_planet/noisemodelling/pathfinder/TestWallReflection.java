/**
 * NoiseModelling is a library capable of producing noise maps. It can be freely used either for research and education, as well as by experts in a professional use.
 * <p>
 * NoiseModelling is distributed under GPL 3 license. You can read a copy of this License in the file LICENCE provided with this software.
 * <p>
 * Official webpage : http://noise-planet.org/noisemodelling.html
 * Contact: contact@noise-planet.org
 */
package org.noise_planet.noisemodelling.pathfinder;

import org.h2.tools.Csv;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.*;
import org.locationtech.jts.io.ParseException;
import org.locationtech.jts.io.WKTReader;
import org.noise_planet.noisemodelling.pathfinder.path.MirrorReceiver;
import org.noise_planet.noisemodelling.pathfinder.path.MirrorReceiversCompute;
import org.noise_planet.noisemodelling.pathfinder.path.Scene;
import org.noise_planet.noisemodelling.pathfinder.profilebuilder.CutPoint;
import org.noise_planet.noisemodelling.pathfinder.profilebuilder.CutPointReceiver;
import org.noise_planet.noisemodelling.pathfinder.profilebuilder.CutPointReflection;
import org.noise_planet.noisemodelling.pathfinder.profilebuilder.CutPointSource;
import org.noise_planet.noisemodelling.pathfinder.profilebuilder.CutPointTopography;
import org.noise_planet.noisemodelling.pathfinder.profilebuilder.CutProfile;
import org.noise_planet.noisemodelling.pathfinder.profilebuilder.ProfileBuilder;
import org.noise_planet.noisemodelling.pathfinder.profilebuilder.ProfileBuilderDecorator;
import org.noise_planet.noisemodelling.pathfinder.profilebuilder.Wall;
import org.noise_planet.noisemodelling.pathfinder.utils.geometry.Orientation;

import java.io.*;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.*;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class TestWallReflection {

    @Test
    public void testCloseReflectionBeforeReceiverEvenWithPointAfterReflection() {
        CutProfile cutProfile = new CutProfile();
        cutProfile.setProfileType(CutProfile.PROFILE_TYPE.REFLECTION);
        cutProfile.cutPoints.add(new CutPointSource(new Coordinate(11.49, 0.0, 2.0)));

        CutPoint reflectionBasePoint = new CutPoint(new Coordinate(1.0, 0.0, 2.0), 0.0, 0.0);
        cutProfile.cutPoints.add(new CutPointReflection(reflectionBasePoint,
                new LineSegment(new Coordinate(1.0, -2.5, 0.0), new Coordinate(1.0, 2.5, 5.0)),
                Collections.emptyList()));

        // This point stands for a later event on the path (for example a diffraction-related point).
        cutProfile.cutPoints.add(new CutPointTopography(new Coordinate(1.2, 0.0, 3.0)));
        cutProfile.cutPoints.add(new CutPointReceiver(new Coordinate(1.49, 0.0, 2.0)));

        assertTrue(cutProfile.hasCloseReflectionBeforeReceiver(0.5),
                "The last reflection before the receiver should trigger filtering even if another point follows it.");
    }

    @Test
    public void testReflectionOutsideReceiverWallDistanceThreshold() {
        CutProfile cutProfile = new CutProfile();
        cutProfile.setProfileType(CutProfile.PROFILE_TYPE.REFLECTION);
        cutProfile.cutPoints.add(new CutPointSource(new Coordinate(11.51, 0.0, 2.0)));

        CutPoint reflectionBasePoint = new CutPoint(new Coordinate(1.0, 0.0, 2.0), 0.0, 0.0);
        cutProfile.cutPoints.add(new CutPointReflection(reflectionBasePoint,
                new LineSegment(new Coordinate(1.0, -2.5, 0.0), new Coordinate(1.0, 2.5, 5.0)),
                Collections.emptyList()));

        cutProfile.cutPoints.add(new CutPointReceiver(new Coordinate(1.50, 0.0, 2.0)));

        assertFalse(cutProfile.hasCloseReflectionBeforeReceiver(0.5),
                "The optional filter must only reject reflections with a receiver-to-wall distance strictly below 0.5 m.");
    }

    @Test
    public void testWideWall() {
        Coordinate cA = new Coordinate(50, 100, 5);
        Coordinate cB = new Coordinate(150, 100, 5);

        Polygon polygon = MirrorReceiversCompute.createWallReflectionVisibilityCone(
                new Coordinate(100, 50, 0.1),
                new LineSegment(cA, cB), 100, 100);

        GeometryFactory factory = new GeometryFactory();
        assertTrue(polygon.intersects(factory.createPoint(new Coordinate(100, 145, 0))));
    }

    @Test
    public void testSourceOnWallSegment() {
        GeometryFactory factory = new GeometryFactory();
        ProfileBuilder profileBuilder = new ProfileBuilder();
        profileBuilder.addBuilding(new Coordinate[]{
                new Coordinate(0, 0, 10),
                new Coordinate(10, 0, 10),
                new Coordinate(10, 10, 10),
                new Coordinate(0, 10, 10)});
        profileBuilder.finishFeeding();
        Scene inputData = new Scene(profileBuilder);
        inputData.addReceiver(new Coordinate(5, -20, 4));
        // The source is exactly on a wall of the building, so the reflection point on this
        // wall is the source itself and no reflection path can be built from it
        inputData.addSource(factory.createPoint(new Coordinate(5, 0, 1)));
        inputData.setComputeHorizontalDiffraction(false);
        inputData.setComputeVerticalDiffraction(false);
        inputData.maxRefDist = 80;
        inputData.maxSrcDist = 180;
        inputData.setReflexionOrder(1);
        PathFinder computeRays = new PathFinder(inputData);
        computeRays.setThreadCount(1);

        Coordinate receiver = inputData.receivers.get(0);
        Envelope receiverPropagationEnvelope = new Envelope(receiver);
        receiverPropagationEnvelope.expandBy(inputData.maxSrcDist);
        List<Wall> buildWalls = inputData.profileBuilder.getWallsIn(receiverPropagationEnvelope);
        MirrorReceiversCompute receiverMirrorIndex = new MirrorReceiversCompute(buildWalls, receiver,
                inputData.reflexionOrder, inputData.maxSrcDist, inputData.maxRefDist);

        DefaultCutPlaneVisitor defaultCutPlaneVisitor = new DefaultCutPlaneVisitor(true, inputData);

        // Must not throw even if the reflection point is the source position
        computeRays.computeReflexion(new PathFinder.ReceiverPointInfo(1, 1, receiver),
                new PathFinder.SourcePointInfo(1, 1, inputData.sourceGeometries.get(0).getCoordinate(), 1.0,
                        new Orientation()), receiverMirrorIndex, defaultCutPlaneVisitor,
                CutPlaneVisitor.PathSearchStrategy.CONTINUE);

        // The degenerate reflection is ignored, no reflection path is expected
        assertTrue(defaultCutPlaneVisitor.cutProfiles.isEmpty());
    }

    @Test
    public void testCubicBuildingReflectionWithinMaxReflectionDistance() {
        // This test reproduces a case where a valid reflection was previously discarded because the
        // wall reflection visibility cone was truncated to (wallDistance + maxRefDist) instead of
        // extending to the full propagation distance.

        GeometryFactory factory = new GeometryFactory();
        double buildingHeight = 10.0;

        // Cubic building 10m x 10m x 10m, front wall facing the source/receiver at y = 0
        ProfileBuilder profileBuilder = new ProfileBuilder();
        Coordinate[] buildingCoordinates = new Coordinate[]{
                new Coordinate(-5, 0, buildingHeight),
                new Coordinate(5, 0, buildingHeight),
                new Coordinate(5, 10, buildingHeight),
                new Coordinate(-5, 10, buildingHeight),
                new Coordinate(-5, 0, buildingHeight)
        };
        profileBuilder.addBuilding(buildingCoordinates, 1);
        profileBuilder.finishFeeding();

        // Receiver 5 m in front of the building, centered, at 4 m height
        Coordinate receiver = new Coordinate(0, -5, 4);
        // Source 50 m from the building, at 1 m height
        Coordinate source = new Coordinate(0, -50, 1);

        Scene inputData = new Scene(profileBuilder);
        inputData.addReceiver(receiver);
        inputData.addSource(factory.createPoint(source));
        inputData.setComputeHorizontalDiffraction(false);
        inputData.setComputeVerticalDiffraction(false);
        inputData.maxRefDist = 20;
        inputData.maxSrcDist = 100;
        inputData.setReflexionOrder(1);

        Envelope receiverPropagationEnvelope = new Envelope(receiver);
        receiverPropagationEnvelope.expandBy(inputData.maxSrcDist);
        List<Wall> buildWalls = inputData.profileBuilder.getWallsIn(receiverPropagationEnvelope);
        MirrorReceiversCompute receiverMirrorIndex = new MirrorReceiversCompute(buildWalls, receiver,
                inputData.reflexionOrder, inputData.maxSrcDist, inputData.maxRefDist);

        List<MirrorReceiver> mirrorResults = receiverMirrorIndex.findCloseMirrorReceivers(source);

        assertFalse(mirrorResults.isEmpty(),
                "Expected the reflection on the building front wall to be found");
    }

    @Test
    public void testReflexionKeepsSkipReceiverStrategy() {
        // A reflection path returning CONTINUE must not cancel a PROCESS_SOURCE_BUT_SKIP_RECEIVER
        // requested by a previous path of the same source (maximum error pruning)
        ProfileBuilder profileBuilder = new ProfileBuilder();
        profileBuilder.addBuilding(new Coordinate[]{new Coordinate(-5, 0, 10), new Coordinate(5, 0, 10),
                new Coordinate(5, 10, 10), new Coordinate(-5, 10, 10), new Coordinate(-5, 0, 10)}, 1);
        profileBuilder.finishFeeding();
        Coordinate receiver = new Coordinate(0, -5, 4);
        Coordinate source = new Coordinate(0, -50, 1);
        Scene inputData = new Scene(profileBuilder);
        inputData.addReceiver(receiver);
        inputData.addSource(new GeometryFactory().createPoint(source));
        inputData.setComputeHorizontalDiffraction(false);
        inputData.setComputeVerticalDiffraction(false);
        inputData.setReflexionOrder(1);
        MirrorReceiversCompute receiverMirrorIndex = new MirrorReceiversCompute(
                profileBuilder.getWallsIn(new Envelope(-100, 100, -100, 100)), receiver,
                inputData.reflexionOrder, inputData.maxSrcDist, inputData.maxRefDist);
        DefaultCutPlaneVisitor visitor = new DefaultCutPlaneVisitor(true, inputData);

        CutPlaneVisitor.PathSearchStrategy strategy = new PathFinder(inputData).computeReflexion(
                new PathFinder.ReceiverPointInfo(0, 0, receiver),
                new PathFinder.SourcePointInfo(0, 0, source, 1.0, new Orientation()), receiverMirrorIndex,
                visitor, CutPlaneVisitor.PathSearchStrategy.PROCESS_SOURCE_BUT_SKIP_RECEIVER);

        assertFalse(visitor.cutProfiles.isEmpty(), "Expected a reflection path");
        assertEquals(CutPlaneVisitor.PathSearchStrategy.PROCESS_SOURCE_BUT_SKIP_RECEIVER, strategy);
    }

    @Test
    public void testDirectPathKeepsSkipReceiverStrategy() {
        // A lateral diffraction path returning CONTINUE must not cancel a PROCESS_SOURCE_BUT_SKIP_RECEIVER
        // requested by the vertical diffraction path of the same source (maximum error pruning)
        ProfileBuilder profileBuilder = new ProfileBuilder();
        profileBuilder.addBuilding(new Coordinate[]{new Coordinate(-5, 0, 10), new Coordinate(5, 0, 10),
                new Coordinate(5, 10, 10), new Coordinate(-5, 10, 10), new Coordinate(-5, 0, 10)}, 1);
        profileBuilder.finishFeeding();
        Coordinate receiver = new Coordinate(0, 20, 4);
        Coordinate source = new Coordinate(0, -20, 1);
        Scene inputData = new Scene(profileBuilder);
        inputData.addReceiver(receiver);
        inputData.addSource(new GeometryFactory().createPoint(source));
        // Only the first path (vertical diffraction) asks to stop, the lateral paths return CONTINUE
        DefaultCutPlaneVisitor visitor = new DefaultCutPlaneVisitor(true, inputData) {
            @Override
            public PathSearchStrategy onNewCutPlane(CutProfile cutProfile) {
                super.onNewCutPlane(cutProfile);
                return cutProfiles.size() == 1 ? PathSearchStrategy.PROCESS_SOURCE_BUT_SKIP_RECEIVER
                        : PathSearchStrategy.CONTINUE;
            }
        };

        CutPlaneVisitor.PathSearchStrategy strategy = new PathFinder(inputData).directPath(
                new PathFinder.SourcePointInfo(0, 0, source, 1.0, new Orientation()),
                new PathFinder.ReceiverPointInfo(0, 0, receiver), true, true, visitor);

        assertTrue(visitor.cutProfiles.size() > 1, "Expected lateral diffraction paths");
        assertEquals(CutPlaneVisitor.PathSearchStrategy.PROCESS_SOURCE_BUT_SKIP_RECEIVER, strategy);
    }

    @Test
    public void testNReflexion() throws ParseException, IOException, SQLException {
        GeometryFactory factory = new GeometryFactory();

        //Create profile builder
        ProfileBuilder profileBuilder = new ProfileBuilder();
        Csv csv = new Csv();
        WKTReader wktReader = new WKTReader();
        double height = 10.0;
        try(ResultSet rs = csv.read(new FileReader(
                TestWallReflection.class.getResource("testNReflexionBuildings.csv").getFile()),
                new String[]{"geom", "id"})) {
            assertTrue(rs.next()); //skip column name
            while(rs.next()) {
                Geometry geometry = wktReader.read(rs.getString(1));
                Coordinate[] coordinates = geometry.getCoordinates();
                coordinates = Arrays.stream(coordinates).map(c -> new Coordinate(c.x, c.y, height)).toArray(Coordinate[]::new);
                profileBuilder.addBuilding(coordinates, rs.getInt(2));
            }
        }
        profileBuilder.finishFeeding();
        assertEquals(5, profileBuilder.getBuildingCount());
        Scene inputData = new Scene(profileBuilder);
        inputData.addReceiver(new Coordinate(599093.85,646227.90, 4));
        inputData.addSource(factory.createPoint(new Coordinate(599095.21, 646283.77, 1)));
        inputData.setComputeHorizontalDiffraction(false);
        inputData.setComputeVerticalDiffraction(false);
        inputData.maxRefDist = 80;
        inputData.maxSrcDist = 180;
        inputData.setReflexionOrder(2);
        PathFinder computeRays = new PathFinder(inputData);
        computeRays.setThreadCount(1);


        Coordinate receiver = inputData.receivers.get(0);
        Envelope receiverPropagationEnvelope = new Envelope(receiver);
        receiverPropagationEnvelope.expandBy(inputData.maxSrcDist);
        List<Wall> buildWalls = inputData.profileBuilder.getWallsIn(receiverPropagationEnvelope);
        MirrorReceiversCompute receiverMirrorIndex = new MirrorReceiversCompute(buildWalls, receiver,
                inputData.reflexionOrder, inputData.maxSrcDist, inputData.maxRefDist);

        // Keep only mirror receivers potentially visible from the source(and its parents)
        List<MirrorReceiver> mirrorResults = receiverMirrorIndex.findCloseMirrorReceivers(inputData.
                sourceGeometries.get(0).getCoordinate());

        assertEquals(4, mirrorResults.size());

        DefaultCutPlaneVisitor defaultCutPlaneVisitor = new DefaultCutPlaneVisitor(true, inputData);

        computeRays.computeReflexion(new PathFinder.ReceiverPointInfo(1, 1, receiver),
                new PathFinder.SourcePointInfo(1, 1, inputData.sourceGeometries.get(0).getCoordinate(), 1.0,
                new Orientation()), receiverMirrorIndex, defaultCutPlaneVisitor, CutPlaneVisitor.PathSearchStrategy.CONTINUE);

        List<CutProfile> profiles = new ArrayList<>(defaultCutPlaneVisitor.cutProfiles);
        // Only one second order reflexion propagation path must be found
        assertEquals(1, profiles.size());

        // Check expected values for the propagation path
        CutProfile firstPath = profiles.get(0);
        // S->Ref->Ref->R
        assertEquals(4, firstPath.cutPoints.size());
        var it = firstPath.cutPoints.iterator();
        assertTrue(it.hasNext());
        CutPoint current = it.next();
        assertInstanceOf(CutPointSource.class, current);
        PathFinderTest.assert3DCoordinateEquals ("Source not equal",
                inputData.sourceGeometries.get(0).getCoordinate(),
                current.coordinate, 1e-12);
        current = it.next();
        assertInstanceOf(CutPointReflection.class, current);
        PathFinderTest.assert3DCoordinateEquals("",
                new Coordinate(599102.81, 646245.83, 2.9), current.coordinate, 0.01);
        current = it.next();
        assertInstanceOf(CutPointReflection.class, current);
        PathFinderTest.assert3DCoordinateEquals("",
                new Coordinate(599092.38, 646235.61, 3.61), current.coordinate, 0.01);
        current = it.next();
        assertInstanceOf(CutPointReceiver.class, current);
    }


    @Test
    public void testNReflexionWithDem() throws ParseException, IOException, SQLException {
        GeometryFactory factory = new GeometryFactory();

        //Create profile builder
        ProfileBuilder profileBuilder = new ProfileBuilder();
        Csv csv = new Csv();
        WKTReader wktReader = new WKTReader();
        double height = 10.0;
        double demHeight = 500.0;
        try(ResultSet rs = csv.read(new FileReader(
                        TestWallReflection.class.getResource("testNReflexionBuildings.csv").getFile()),
                new String[]{"geom", "id"})) {
            assertTrue(rs.next()); //skip column name
            while(rs.next()) {
                Geometry geometry = wktReader.read(rs.getString(1));
                Coordinate[] coordinates = geometry.getCoordinates();
                coordinates = Arrays.stream(coordinates).map(c -> new Coordinate(c.x, c.y, height + demHeight)).toArray(Coordinate[]::new);
                profileBuilder.addBuilding(coordinates, rs.getInt(2));
            }
        }
        profileBuilder.addTopographicPoint(new Coordinate(598962.08,646370.83,demHeight));
        profileBuilder.addTopographicPoint(new Coordinate(599252.92,646370.11,demHeight));
        profileBuilder.addTopographicPoint(new Coordinate(599254.37,646100.19,demHeight));
        profileBuilder.addTopographicPoint(new Coordinate(598913.00,646104.52,demHeight));
        profileBuilder.finishFeeding();
        assertEquals(5, profileBuilder.getBuildingCount());
        Scene inputData = new Scene(profileBuilder);
        inputData.addReceiver(new Coordinate(599093.85,646227.90, demHeight + 4.0));
        inputData.addSource(factory.createPoint(new Coordinate(599095.21, 646283.77, demHeight + 1.0)));
        inputData.setComputeHorizontalDiffraction(false);
        inputData.setComputeVerticalDiffraction(false);
        inputData.maxRefDist = 80;
        inputData.maxSrcDist = 180;
        inputData.setReflexionOrder(2);
        PathFinder computeRays = new PathFinder(inputData);
        computeRays.setThreadCount(1);


        Coordinate receiver = inputData.receivers.get(0);
        Envelope receiverPropagationEnvelope = new Envelope(receiver);
        receiverPropagationEnvelope.expandBy(inputData.maxSrcDist);
        List<Wall> buildWalls = inputData.profileBuilder.getWallsIn(receiverPropagationEnvelope);
        MirrorReceiversCompute receiverMirrorIndex = new MirrorReceiversCompute(buildWalls, receiver,
                inputData.reflexionOrder, inputData.maxSrcDist, inputData.maxRefDist);

        // Keep only mirror receivers potentially visible from the source(and its parents)
        List<MirrorReceiver> mirrorResults = receiverMirrorIndex.findCloseMirrorReceivers(inputData.
                sourceGeometries.get(0).getCoordinate());

        assertEquals(4, mirrorResults.size());

        DefaultCutPlaneVisitor defaultCutPlaneVisitor = new DefaultCutPlaneVisitor(true, inputData);

        computeRays.computeReflexion(new PathFinder.ReceiverPointInfo(1, 1, receiver),
                new PathFinder.SourcePointInfo(1, 1, inputData.sourceGeometries.get(0).getCoordinate(), 1.0,
                        new Orientation()), receiverMirrorIndex, defaultCutPlaneVisitor, CutPlaneVisitor.PathSearchStrategy.CONTINUE);

        List<CutProfile> profiles = new ArrayList<>(defaultCutPlaneVisitor.cutProfiles);
        // Only one second order reflexion propagation path must be found
        assertEquals(1, profiles.size());

        // Check expected values for the propagation path
        CutProfile firstPath = profiles.get(0);
        // S->Ref->Ref->R
        assertEquals(4, firstPath.cutPoints.size());
        var it = firstPath.cutPoints.iterator();
        assertTrue(it.hasNext());
        CutPoint current = it.next();
        assertInstanceOf(CutPointSource.class, current);
        PathFinderTest.assert3DCoordinateEquals ("Source not equal",
                inputData.sourceGeometries.get(0).getCoordinate(),
                current.coordinate, 1e-12);
        current = it.next();
        assertInstanceOf(CutPointReflection.class, current);
        PathFinderTest.assert3DCoordinateEquals("",
                new Coordinate(599102.81, 646245.83, 502.9), current.coordinate, 0.01);
        current = it.next();
        assertInstanceOf(CutPointReflection.class, current);
        PathFinderTest.assert3DCoordinateEquals("",
                new Coordinate(599092.38, 646235.61, 503.61), current.coordinate, 0.01);
        current = it.next();
        assertInstanceOf(CutPointReceiver.class, current);
    }

    /**
     * Walls far from the source-receiver segments do not change the reflection paths
     */
    @Test
    public void testFarWallsDoNotChangeReflections() {
        List<String> reflections = computeReflectionPaths(false);
        assertEquals(5, reflections.size());
        assertEquals(reflections, computeReflectionPaths(true));
    }

    private static List<String> computeReflectionPaths(boolean addFarWalls) {
        ProfileBuilder profileBuilder = new ProfileBuilder();
        List<Double> alphas = Collections.nCopies(8, 0.1);
        // Walls around the receiver
        profileBuilder.addWall(new Coordinate[]{new Coordinate(20, 35, 20), new Coordinate(80, 35, 20)}, alphas, -1);
        profileBuilder.addWall(new Coordinate[]{new Coordinate(-10, 0, 15), new Coordinate(-10, 40, 15)}, alphas, -1);
        if (addFarWalls) {
            // More than maxRefDist away from the source-receiver segments, but in propagation range
            for (int i = 0; i < 10; i++) {
                for (int j = 0; j < 5; j++) {
                    double x = -200 + i * 50;
                    double y = 200 + j * 50;
                    profileBuilder.addWall(new Coordinate[]{new Coordinate(x, y, 20), new Coordinate(x + 20, y + 10, 20)},
                            alphas, -1);
                }
            }
        }
        profileBuilder.finishFeeding();
        Scene scene = new ProfileBuilderDecorator(profileBuilder)
                .addSource(0, 0, 60)
                .addSource(50, 0, 60)
                .addSource(100, 0, 60)
                .addReceiver(50, 20, 4)
                .build();
        scene.reflexionOrder = 2;
        scene.maxSrcDist = 500;
        scene.maxRefDist = 50;
        DefaultCutPlaneVisitor visitor = new DefaultCutPlaneVisitor(true);
        PathFinder pathFinder = new PathFinder(scene);
        pathFinder.setThreadCount(1);
        pathFinder.run(visitor);
        List<String> reflections = new ArrayList<>();
        for (CutProfile cutProfile : visitor.cutProfiles) {
            if (cutProfile.getProfileType() == CutProfile.PROFILE_TYPE.REFLECTION) {
                StringBuilder path = new StringBuilder(cutProfile.getSource().getCoordinate().toString());
                for (CutPoint cutPoint : cutProfile.cutPoints) {
                    if (cutPoint instanceof CutPointReflection) {
                        path.append(' ').append(((CutPointReflection) cutPoint).wall);
                    }
                }
                reflections.add(path.toString());
            }
        }
        Collections.sort(reflections);
        return reflections;
    }

    /**
     * Order 2 reflection in a street canyon whose middle leg (between the two reflection points) is blocked by a
     * building, with diffraction over roofs disabled: the whole path must be rejected, not emitted with the first
     * reflection point dropped.
     */
    @Test
    public void testSecondOrderReflectionBlockedBetweenReflectionPoints() {
        GeometryFactory factory = new GeometryFactory();
        ProfileBuilder profileBuilder = new ProfileBuilder();
        // North facade along y = 10, south facade along y = -10
        profileBuilder.addBuilding(new Coordinate[]{new Coordinate(-20, 10, 10), new Coordinate(60, 10, 10),
                new Coordinate(60, 20, 10), new Coordinate(-20, 20, 10), new Coordinate(-20, 10, 10)}, 1);
        profileBuilder.addBuilding(new Coordinate[]{new Coordinate(-20, -20, 10), new Coordinate(60, -20, 10),
                new Coordinate(60, -10, 10), new Coordinate(-20, -10, 10), new Coordinate(-20, -20, 10)}, 2);
        // Small building between the reflection points (10, 10) and (30, -10)
        profileBuilder.addBuilding(new Coordinate[]{new Coordinate(14, 3, 4), new Coordinate(17, 3, 4),
                new Coordinate(17, 7, 4), new Coordinate(14, 7, 4), new Coordinate(14, 3, 4)}, 3);
        profileBuilder.finishFeeding();

        Scene inputData = new Scene(profileBuilder);
        inputData.addSource(factory.createPoint(new Coordinate(0, 0, 2)));
        inputData.addReceiver(new Coordinate(40, 0, 2));
        inputData.setComputeHorizontalDiffraction(false);
        inputData.setComputeVerticalDiffraction(false);
        inputData.maxRefDist = 50;
        inputData.maxSrcDist = 150;
        inputData.setReflexionOrder(2);
        PathFinder computeRays = new PathFinder(inputData);
        computeRays.setThreadCount(1);
        DefaultCutPlaneVisitor defaultCutPlaneVisitor = new DefaultCutPlaneVisitor(true, inputData);
        computeRays.run(defaultCutPlaneVisitor);

        int singleReflections = 0;
        for (CutProfile profile : defaultCutPlaneVisitor.cutProfiles) {
            List<CutPoint> reflections = new ArrayList<>();
            for (CutPoint cutPoint : profile.cutPoints) {
                if (cutPoint instanceof CutPointReflection) {
                    reflections.add(cutPoint);
                }
            }
            // A single reflection between the two facades is specular only at mid-distance (x = 20)
            if (reflections.size() == 1) {
                assertEquals(20, reflections.get(0).coordinate.x, 0.01);
                singleReflections++;
            }
        }
        assertTrue(singleReflections > 0);
    }
}
