/**
 * NoiseModelling is a library capable of producing noise maps. It can be freely used either for research and education, as well as by experts in a professional use.
 * <p>
 * NoiseModelling is distributed under GPL 3 license. You can read a copy of this License in the file LICENCE provided with this software.
 * <p>
 * Official webpage : http://noise-planet.org/noisemodelling.html
 * Contact: contact@noise-planet.org
 */

package org.noise_planet.noisemodelling.pathfinder;


import org.h2gis.functions.spatial.edit.ST_UpdateZ;
import org.h2gis.functions.spatial.linear_referencing.ST_LineInterpolatePoint;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.*;
import org.locationtech.jts.io.ParseException;
import org.locationtech.jts.io.WKTReader;
import org.locationtech.jts.math.Vector3D;
import org.noise_planet.noisemodelling.pathfinder.path.Scene;
import org.noise_planet.noisemodelling.pathfinder.profilebuilder.*;
import org.noise_planet.noisemodelling.pathfinder.utils.geometry.JTSUtility;
import org.noise_planet.noisemodelling.pathfinder.utils.geometry.Orientation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.noise_planet.noisemodelling.pathfinder.PathFinder.splitLineStringIntoPoints;


public class TestPathFinder {
    private static final Logger LOGGER = LoggerFactory.getLogger(TestPathFinder.class);

    @Test
    public void testMeanPlane() {
        Coordinate sGround = new Coordinate(10, 10, 0);
        Coordinate rGround = new Coordinate(200, 50, 10);
        LineSegment segBottom = new LineSegment(new Coordinate(120, -20, 0),
                new Coordinate(120, 80, 0));
        LineSegment segTop = new LineSegment(new Coordinate(185, -5, 10),
                new Coordinate(185, 75, 10));
        LineSegment SgroundRGround = new LineSegment(sGround,
                rGround);

        Coordinate O1 = segBottom.lineIntersection(SgroundRGround);
        O1.z = segBottom.p0.z;
        Coordinate O2 = segTop.lineIntersection(SgroundRGround);
        O2.z = segTop.p0.z;
        List<Coordinate> uv = new ArrayList<>();
        uv.add(new Coordinate(sGround.distance(sGround), sGround.z));
        uv.add(new Coordinate(sGround.distance(O1), O1.z));
        uv.add(new Coordinate(sGround.distance(O2), O2.z));
        uv.add(new Coordinate(sGround.distance(rGround), rGround.z));

        double[] ab = JTSUtility.getMeanPlaneCoefficients(uv.toArray(new Coordinate[uv.size()]));
        double slope = ab[0];
        double intercept = ab[1];

        assertEquals(0.05, slope, 0.01);
        assertEquals(-2.83, intercept, 0.01);

        uv = new ArrayList<>();
        uv.add(new Coordinate(sGround.distance(sGround), sGround.z));
        uv.add(new Coordinate(sGround.distance(O1), O1.z));
        uv.add(new Coordinate(sGround.distance(O2), O2.z));

        ab = JTSUtility.getMeanPlaneCoefficients(uv.toArray(new Coordinate[uv.size()]));
        slope = ab[0];
        intercept = ab[1];
        assertEquals(0.05, slope, 0.01);
        assertEquals(-2.33, intercept, 0.01);
    }

    @Test
    public void TestSplitLineSourceIntoPoints() {
        GeometryFactory factory = new GeometryFactory();
        List<Coordinate> sourcePoints = new ArrayList<>();
        // source line is split in 3 parts of 2.5 meters
        // This is because minimal receiver-source distance is equal to 5 meters
        // The constrain is distance / 2.0 so 2.5 meters
        // The source length is equals to 5 meters
        // It can be equally split in 2 segments of 2.5 meters each, for each segment the nearest point is retained
        LineString geom = factory.createLineString(new Coordinate[]{new Coordinate(1,2,0),
                new Coordinate(4,2,0), new Coordinate(4, 0, 0)});
        Coordinate receiverCoord = new Coordinate(-4, 2, 0);
        Coordinate nearestPoint = JTSUtility.getNearestPoint(receiverCoord, geom);
        double segmentSizeConstraint = Math.max(1, receiverCoord.distance3D(nearestPoint) / 2.0);
        assertEquals(2.5, splitLineStringIntoPoints(geom , segmentSizeConstraint, sourcePoints), 1e-6);
        assertEquals(2, sourcePoints.size());
        assertEquals(0, new Coordinate(2.25, 2, 0).distance3D(sourcePoints.get(0)), 1e-6);
        assertEquals(0, new Coordinate(4, 1.25, 0).distance3D(sourcePoints.get(1)), 1e-6);
    }

    @Test
    public void TestSplitLineSourceIntoPointsRegression() throws ParseException, SQLException {
        WKTReader wktReader = new WKTReader();
        LineString lineSource = (LineString) wktReader.read("LINESTRING (171698.4427670392 177701.00951635558, 171706.8669046766 " +
                "177687.91784651205, 171712.97191399403 177677.7644841401, 171720.4437829301 177663.66767532472, " +
                "171728.96676823843 177647.13902381528, 171734.72943947717 177634.77051055804, 171739.0868822124 " +
                "177625.43309380766, 171745.47147686878 177610.67544839345, 171753.22554062092 177591.36253726296, " +
                "171759.58780549894 177571.8658362897, 171769.10714508523 177535.77365270816, 171772.756902288 177519" +
                ".09122776985, 171776.23273920204 177500.27220100444, 171778.51597507883 177485.76444646623, 171780" +
                ".4296797503 177467.1168851778, 171781.83025393772 177445.0297520226, 171789.99859531887 177262" +
                ".8134907158, 171791.8784187642 177220.3374281656, 171793.76627182262 177175.94801528286, 171794" +
                ".85835770285 177143.55845900718, 171796.33670644296 177099.5455712648, 171804.84062152542 176921" +
                ".4135355642, 171805.81436789143 176907.24518988002, 171807.89555734128 176888.98771900777, 171813" +
                ".93869655454 176851.86881521158, 171816.43073227373 176841.3444906231, 171819.2233892781 176829" +
                ".58662367053, 171826.7446807982 176804.04324781243, 171836.06368822214 176775.90431953594, 171841" +
                ".44715023096 176760.3082989417, 171842.8699331516 176756.52086056024, 171846.55237681692 176747" +
                ".3253388824)");
        List<Coordinate> sourcePoints = new ArrayList<>();
        splitLineStringIntoPoints(lineSource, 1550.50, sourcePoints);
        assertEquals(1, sourcePoints.size());
        // Check if the point is the middle point of the line
        Coordinate expectedPoint = ST_LineInterpolatePoint.execute(lineSource, 0.5).getCoordinate();
        assertEquals(0, expectedPoint.distance(sourcePoints.get(0)), 1e-6);
    }

    @Test
    public void TestSplitRegression() throws ParseException {
        LineString geom = (LineString)new WKTReader().read("LINESTRING (26.3 175.5 0.0000034909259558, 111.9 90.9 0, 123 -70.9 0, 345.2 -137.8 0)");
        double constraint = 82.98581729762442;
        List<Coordinate> pts = new ArrayList<>();
        splitLineStringIntoPoints(geom, constraint, pts);
        for(Coordinate pt : pts) {
            assertNotNull(pt);
        }
        assertEquals(7, pts.size());
    }

    /**
     * A line source whose nearest point is within maxSrcDist must give at least one source point, even when the
     * middle of its sections is farther than maxSrcDist.
     */
    @Test
    public void testLineSourceReachingMaxSrcDistIsKept() {
        GeometryFactory factory = new GeometryFactory();
        Coordinate receiver = new Coordinate(0, 0, 4);
        // Roads on the receiver axis starting 140 m away: section midpoints are 170 m away
        LineString shortRoad = factory.createLineString(new Coordinate[]{
                new Coordinate(140, 0, 0.05), new Coordinate(200, 0, 0.05)});
        LineString longRoad = factory.createLineString(new Coordinate[]{
                new Coordinate(140, 0, 0.05), new Coordinate(440, 0, 0.05)});
        for (LineString road : Arrays.asList(shortRoad, longRoad)) {
            Scene scene = new Scene(new ProfileBuilder().finishFeeding());
            scene.addSource(1L, road);
            scene.addReceiver(1L, receiver);
            scene.maxSrcDist = 150;
            scene.setReflexionOrder(0);
            DefaultCutPlaneVisitor out = new DefaultCutPlaneVisitor(true);
            PathFinder pathFinder = new PathFinder(scene);
            pathFinder.setThreadCount(1);
            pathFinder.run(out);
            // only the part of the road reaching 150 m is kept, clipped to 140 m to 150 m
            // so the section midpoint is 145 m away
            assertEquals(1, out.cutProfiles.size());
            assertEquals(145, out.cutProfiles.getFirst().getSource().getCoordinate().x, 1e-6);
            // the emission coefficient (li) must match the length of the clipped line source,
            // i.e. a single point source representing the 10 m of road kept within range
            assertEquals(10, out.cutProfiles.getFirst().getSource().li, 1e-6);
        }
    }

    /**
     * Verifies that a line source whose two end points both lie outside the maximum propagation distance is
     * still taken into account when only a part of it crosses the propagation circle.
     * <p>
     * In {@link PathFinder#computeRaysAtPosition}, when the source is not properly contained inside the
     * propagation circle ({@code containsProperly == false}), the source is intersected with the circle so only
     * the clipped part is kept. This test uses a vertical road at x = 147 m, both ends ~167 m away from the
     * receiver (outside the 150 m circle), and checks that the resulting point source matches the clipped chord.
     */
    @Test
    public void testLineSourceBothEndsOutsideMaxSrcDistIsClipped() {
        GeometryFactory factory = new GeometryFactory();
        Coordinate receiver = new Coordinate(0, 0, 4);
        // Vertical road at x = 147 m: both ends are ~167 m away (outside the 150 m circle) so only the
        // chord crossing the propagation circle is kept. The clipped chord length is 2 * sqrt(150^2 - 147^2).
        LineString road = factory.createLineString(new Coordinate[]{
                new Coordinate(147, -80, 0.05), new Coordinate(147, 80, 0.05)});
        Scene scene = new Scene(new ProfileBuilder().finishFeeding());
        scene.addSource(1L, road);
        scene.addReceiver(1L, receiver);
        scene.maxSrcDist = 150;
        scene.setReflexionOrder(0);
        DefaultCutPlaneVisitor out = new DefaultCutPlaneVisitor(true);
        PathFinder pathFinder = new PathFinder(scene);
        pathFinder.setThreadCount(1);
        pathFinder.run(out);
        // the whole chord is shorter than the segmentation distance, so it is kept as a single point source
        assertEquals(1, out.cutProfiles.size());
        assertEquals(147, out.cutProfiles.getFirst().getSource().getCoordinate().x, 1e-6);
        assertEquals(0, out.cutProfiles.getFirst().getSource().getCoordinate().y, 1e-6);
        // li matches the length of the clipped chord (tolerance accounts for the circle being approximated by a polygon)
        assertEquals(2 * Math.sqrt(150.0 * 150.0 - 147.0 * 147.0), out.cutProfiles.getFirst().getSource().li, 1.0);
    }

    /**
     * Verifies that when a line source with overlapping legs (a road going out and back on the same track) is clipped
     * to the propagation circle, each leg keeps its own direction instead of being merged into a single line.
     * <p>
     * Intersecting the whole source at once would collapse the overlapping outbound and return legs, losing the
     * return leg's sound contribution and its opposite heading. The source is therefore clipped leg by leg so both
     * the outbound (+x, yaw 90) and the return (-x, yaw 270) headings remain present after clipping.
     */
    @Test
    public void testLineSourceReturnLegPreservedAfterClipping() {
        GeometryFactory factory = new GeometryFactory();
        Coordinate receiver = new Coordinate(0, 0, 4);
        // Road running from the receiver to (200, 0) and back on the same track; maxSrcDist clips each
        // leg to 0 -> 150 m, so both legs contribute within the propagation circle.
        LineString road = factory.createLineString(new Coordinate[]{
                new Coordinate(0, 0, 0.05), new Coordinate(200, 0, 0.05), new Coordinate(0, 0, 0.05)});
        Scene scene = new Scene(new ProfileBuilder().finishFeeding());
        scene.addSource(1L, road);
        scene.addReceiver(1L, receiver);
        scene.maxSrcDist = 150;
        scene.setReflexionOrder(0);
        DefaultCutPlaneVisitor out = new DefaultCutPlaneVisitor(true);
        PathFinder pathFinder = new PathFinder(scene);
        pathFinder.setThreadCount(1);
        pathFinder.run(out);
        boolean hasOutbound = false;
        boolean hasReturn = false;
        for (CutProfile profile : out.cutProfiles) {
            double yaw = profile.getSource().orientation.yaw;
            if (Math.abs(yaw - 90) < 1e-6) {
                hasOutbound = true;
            }
            if (Math.abs(yaw - 270) < 1e-6) {
                hasReturn = true;
            }
        }
        assertTrue(hasOutbound, "outbound leg (+x, yaw 90) should be kept");
        assertTrue(hasReturn, "return leg (-x, yaw 270) should be kept");
    }

    /**
     * Verifies that dense vertices of a road are concatenated into their contiguous in-range portion before being
     * split into point sources.
     * <p>
     * A road on the receiver axis with a vertex every 0.1 m from 140 m to 200 m and a max propagation distance of
     * 150 m keeps only the 140 m to 150 m portion. The contiguous clipped pieces must be merged so the whole 10 m run
     * is turned into a single point source carrying {@code li = 10}; emitting one point per 0.1 m vertex (as a naive
     * per-segment clipping would) would instead produce hundreds of tiny sources.
     */
    @Test
    public void testDenseRoadVerticesConcatenatedBeforeSplitting() {
        GeometryFactory factory = new GeometryFactory();
        Coordinate receiver = new Coordinate(0, 0, 4);
        ArrayList<Coordinate> vertices = new ArrayList<>();
        for (int i = 0; i <= 600; i++) {
            vertices.add(new Coordinate(140 + i * 0.1, 0, 0.05));
        }
        LineString road = factory.createLineString(vertices.toArray(new Coordinate[0]));
        Scene scene = new Scene(new ProfileBuilder().finishFeeding());
        scene.addSource(1L, road);
        scene.addReceiver(1L, receiver);
        scene.maxSrcDist = 150;
        scene.setReflexionOrder(0);
        DefaultCutPlaneVisitor out = new DefaultCutPlaneVisitor(true);
        PathFinder pathFinder = new PathFinder(scene);
        pathFinder.setThreadCount(1);
        pathFinder.run(out);
        // only the contiguous 140 m to 150 m portion is kept and split as a single point source
        assertEquals(1, out.cutProfiles.size());
        assertEquals(10, out.cutProfiles.getFirst().getSource().li, 1e-6);
    }

    /**
     * Test regression on https://github.com/Universite-Gustave-Eiffel/NoiseModelling/issues/890
     * Each point source of a line source must be oriented along the line segment it lies on
     *
     * @throws ParseException
     */
    @Test
    public void TestLineSourceOrientationFollowsSegment() throws ParseException {
        Scene scene = new ProfileBuilderDecorator(new ProfileBuilder().finishFeeding())
                .addSource(new WKTReader().read("LINESTRING (0 0 0.05, 100 0 0.05, 100 100 0.05)"))
                .addReceiver(50, 50, 4)
                .build();
        for (CutProfile cutProfile : computeCutProfiles(scene)) {
            CutPointSource source = cutProfile.getSource();
            // the first segment heads east (yaw 90), the second one heads north (yaw 0)
            assertEquals(source.getCoordinate().y == 0 ? 90 : 0, source.orientation.yaw, 1e-6);
        }
    }

    /**
     * The point sources of a line source that doubles back over itself must keep the heading of their own leg
     *
     * @throws ParseException
     */
    @Test
    public void TestLineSourceOrientationOnReturnLeg() throws ParseException {
        Scene scene = new ProfileBuilderDecorator(new ProfileBuilder().finishFeeding())
                .addSource(new WKTReader().read("LINESTRING (0 0 0.05, 100 0 0.05, 0 0 0.05)"))
                .addReceiver(50, 50, 4)
                .build();
        int east = 0;
        int west = 0;
        for (CutProfile cutProfile : computeCutProfiles(scene)) {
            double yaw = (cutProfile.getSource().orientation.yaw + 360) % 360;
            if (Math.abs(yaw - 90) < 1e-6) {
                east++;
            } else if (Math.abs(yaw - 270) < 1e-6) {
                west++;
            }
        }
        // the outward leg heads east, the return leg heads west
        assertTrue(east > 0);
        assertEquals(east, west);
    }

    /**
     * The user PITCH and ROLL of a line source must be kept on its point sources
     *
     * @throws ParseException
     */
    @Test
    public void TestLineSourceUserPitchAndRoll() throws ParseException {
        Scene scene = new ProfileBuilderDecorator(new ProfileBuilder().finishFeeding())
                .addReceiver(50, 50, 4)
                .build();
        scene.addSource(1L, new WKTReader().read("LINESTRING (0 0 0.05, 0 100 0.05)"), new Orientation(0, 30, 10));
        for (CutProfile cutProfile : computeCutProfiles(scene)) {
            Orientation orientation = cutProfile.getSource().orientation;
            assertEquals(0, orientation.yaw, 1e-6);
            assertEquals(30, orientation.pitch, 1e-6);
            assertEquals(10, orientation.roll, 1e-6);
        }
    }

    /**
     * The user PITCH must also be applied on east-west lines. The previous world axis rotation
     * left it unchanged because the segment was parallel to the pitch axis.
     *
     * @throws ParseException
     */
    @Test
    public void TestLineSourceUserPitchOnEastLine() throws ParseException {
        Scene scene = new ProfileBuilderDecorator(new ProfileBuilder().finishFeeding())
                .addReceiver(50, 50, 4)
                .build();
        scene.addSource(1L, new WKTReader().read("LINESTRING (0 0 0.05, 100 0 0.05)"), new Orientation(0, 30, 0));
        for (CutProfile cutProfile : computeCutProfiles(scene)) {
            Orientation orientation = cutProfile.getSource().orientation;
            assertEquals(90, orientation.yaw, 1e-6);
            assertEquals(30, orientation.pitch, 1e-6);
        }
    }

    /**
     * The user PITCH must be applied for every horizontal heading, not only north-south lines.
     *
     * @throws ParseException
     */
    @Test
    public void TestLineSourceUserPitchOnDiagonalLine() throws ParseException {
        Scene scene = new ProfileBuilderDecorator(new ProfileBuilder().finishFeeding())
                .addReceiver(50, 50, 4)
                .build();
        scene.addSource(1L, new WKTReader().read("LINESTRING (0 0 0.05, 100 100 0.05)"), new Orientation(0, 30, 0));
        for (CutProfile cutProfile : computeCutProfiles(scene)) {
            Orientation orientation = cutProfile.getSource().orientation;
            assertEquals(45, orientation.yaw, 1e-6);
            assertEquals(30, orientation.pitch, 1e-6);
        }
    }

    /**
     * A degenerate segment must not produce an arbitrary heading.
     */
    @Test
    public void TestOrientationFromDegenerateSegment() {
        Orientation orientation = Orientation.fromSegmentDirection(new Vector3D(0, 0, 0), new Orientation(10, 20, 30));
        assertEquals(10, orientation.yaw, 1e-6);
        assertEquals(20, orientation.pitch, 1e-6);
        assertEquals(30, orientation.roll, 1e-6);
    }

    /**
     * A line source with duplicated coordinates must keep a well defined heading.
     *
     * @throws ParseException
     */
    @Test
    public void TestLineSegmentDirectionWithDuplicateCoordinates() throws ParseException {
        LineString line = (LineString) new WKTReader().read("LINESTRING (0 0 0, 0 0 0, 100 0 0)");
        Vector3D direction = PathFinder.lineSegmentDirection(line, 0);
        assertEquals(100, direction.getX(), 1e-6);
        assertEquals(0, direction.getY(), 1e-6);
        assertEquals(0, direction.getZ(), 1e-6);
    }

    /**
     * A fully degenerate line source falls back to a fixed heading.
     *
     * @throws ParseException
     */
    @Test
    public void TestLineSegmentDirectionOnFullyDegenerateLine() throws ParseException {
        LineString line = (LineString) new WKTReader().read("LINESTRING (5 5 10, 5 5 10)");
        Vector3D direction = PathFinder.lineSegmentDirection(line, 0);
        assertEquals(0, direction.getX(), 1e-6);
        assertEquals(1, direction.getY(), 1e-6);
        assertEquals(0, direction.getZ(), 1e-6);
    }

    private static List<CutProfile> computeCutProfiles(Scene scene) {
        DefaultCutPlaneVisitor propDataOut = new DefaultCutPlaneVisitor(true);
        PathFinder computeRays = new PathFinder(scene);
        computeRays.setThreadCount(1);
        computeRays.run(propDataOut);
        assertFalse(propDataOut.cutProfiles.isEmpty());
        return new ArrayList<>(propDataOut.cutProfiles);
    }

    /**
     * Test vertical edge diffraction ray computation
     *
     */
    @Test
    public void TestcomputeVerticalEdgeDiffractionRayOverBuilding() throws ParseException {
        GeometryFactory factory = new GeometryFactory();
        WKTReader wktReader = new WKTReader(factory);
        //Scene dimension
        //Envelope cellEnvelope = new Envelope(new Coordinate(0, 0, 0.), new Coordinate(20, 15, 0.));
        //Create obstruction test object
        ProfileBuilder profileBuilder = new ProfileBuilder();
        profileBuilder.addBuilding(wktReader.read("POLYGON((5 5  4.3, 7 5  4.3, 7 6  4.3, 8 6  4.3, 8 8  4.3, 5 8  4.3, 5 5  4.3))"));
        profileBuilder.addBuilding(wktReader.read("POLYGON((9 7  4.3, 10 7  4.3, 10 9  4.3, 9 9  4.3, 9 7  4.3))"));
        profileBuilder.finishFeeding();

        Scene processData = new Scene(profileBuilder);
        PathFinder computeRays = new PathFinder(processData);
        Coordinate p1 = new Coordinate(4, 3, 3);
        Coordinate p2 = new Coordinate(13, 10, 6.7);

        // Check the computation of convex corners of a building
        List<Coordinate> b1OffsetRoof = profileBuilder.getWideAnglePointsOnPolygon(profileBuilder.getBuildings().get(0).getGeometry().getExteriorRing(), Math.PI * (1 + 1 / 16.0), Math.PI * (2 - (1 / 16.)));
        int i = 0;
        assertEquals(0, new Coordinate(5, 5).distance(b1OffsetRoof.get(i++)), 2 * ProfileBuilder.wideAngleTranslationEpsilon);
        assertEquals(0, new Coordinate(7, 5).distance(b1OffsetRoof.get(i++)), 2 * ProfileBuilder.wideAngleTranslationEpsilon);
        assertEquals(0, new Coordinate(8, 6).distance(b1OffsetRoof.get(i++)), 2 * ProfileBuilder.wideAngleTranslationEpsilon);
        assertEquals(0, new Coordinate(8, 8).distance(b1OffsetRoof.get(i++)), 2 * ProfileBuilder.wideAngleTranslationEpsilon);
        assertEquals(0, new Coordinate(5, 8).distance(b1OffsetRoof.get(i++)), 2 * ProfileBuilder.wideAngleTranslationEpsilon);
        assertEquals(0, new Coordinate(5, 5).distance(b1OffsetRoof.get(i++)), 2 * ProfileBuilder.wideAngleTranslationEpsilon);


        List<Coordinate> ray = computeRays.computeSideHull(true, p1, p2);
        i = 0;
        assertEquals(0, p1.distance(ray.get(i++)), 0.02);
        assertEquals(0, new Coordinate(5, 8).distance(ray.get(i++)), 0.02);
        assertEquals(0, p2.distance(ray.get(i++)), 0.02);


        ray = computeRays.computeSideHull(false, p1, p2);
        i = 0;
        assertEquals(0, p1.distance(ray.get(i++)), 0.02);
        assertEquals(0, new Coordinate(7, 5).distance(ray.get(i++)), 0.02);
        assertEquals(0, p2.distance(ray.get(i++)), 0.02);


        ray = computeRays.computeSideHull(false, p2, p1);
        i = 0;
        assertEquals(0, p2.distance(ray.get(i++)), 0.02);
        assertEquals(0, new Coordinate(5, 8).distance(ray.get(i++)), 0.02);
        assertEquals(0, p1.distance(ray.get(i++)), 0.02);

        ray = computeRays.computeSideHull(true, p2, p1);
        i = 0;
        assertEquals(0, p2.distance(ray.get(i++)), 0.02);
        assertEquals(0, new Coordinate(7, 5).distance(ray.get(i++)), 0.02);
        assertEquals(0, p1.distance(ray.get(i++)), 0.02);
    }

    /**
     * Test vertical edge diffraction ray computation with receiver in concave building
     *
     * @throws ParseException
     */
    @Test
    public void TestConcaveVerticalEdgeDiffraction() throws ParseException {
        GeometryFactory factory = new GeometryFactory();
        WKTReader wktReader = new WKTReader(factory);
        //Scene dimension
        //Envelope cellEnvelope = new Envelope(new Coordinate(0, 0, 0.), new Coordinate(20, 15, 0.));
        //Create obstruction test object
        ProfileBuilder profileBuilder = new ProfileBuilder();
        profileBuilder.addBuilding(wktReader.read("POLYGON((5 6 4, 4 5 4, 7 5 4, 7 8 4, 4 8 4, 5 7 4, 5 6 4))"), -1);
        profileBuilder.addBuilding(wktReader.read("POLYGON((9 7 4, 11 7 4, 11 11 4, 9 11 4, 9 7 4))"), -1);
        profileBuilder.addBuilding(wktReader.read("POLYGON((12 8 4, 13 8 4, 13 10 4, 12 10 4, 12 8 4))"), -1);
        profileBuilder.addBuilding(wktReader.read("POLYGON((10 4 4, 11 4 4, 11 6 4, 10 6 4, 10 4 4))"), -1);
        profileBuilder.finishFeeding();

        Scene processData = new Scene(profileBuilder);
        PathFinder computeRays = new PathFinder(processData);
        Coordinate p1 = new Coordinate(4.5, 6.5, 1.6);
        Coordinate p2 = new Coordinate(14, 6.5, 1.6);

        List<Coordinate> ray = computeRays.computeSideHull(true, p1, p2);
        assertFalse(ray.isEmpty());
        ray = computeRays.computeSideHull(false, p1, p2);
        assertFalse(ray.isEmpty());
        ray = computeRays.computeSideHull(false, p2, p1);
        assertFalse(ray.isEmpty());
        ray = computeRays.computeSideHull(true, p2, p1);
        assertFalse(ray.isEmpty());
    }

    /**
     * Test vertical edge diffraction ray computation.
     * If the diffraction plane goes under the ground, reject the path
     * @throws ParseException
     */
    @Test
    public void TestVerticalEdgeDiffractionAirplaneSource() throws ParseException {
        GeometryFactory factory = new GeometryFactory();
        WKTReader wktReader = new WKTReader(factory);
        //Scene dimension
        Envelope cellEnvelope = new Envelope();
        Coordinate source = new Coordinate(223512.78, 6757739.7, 500.0);
        Coordinate receiver = new Coordinate(223392.04632028608, 6757724.944483406, 2.0);
        //Create obstruction test object
        ProfileBuilder profileBuilder = new ProfileBuilder();
        Polygon polygon = (Polygon) wktReader.read("POLYGON ((223393 6757706 13, 223402 6757696 13, 223409 6757703 13, 223411 6757705 13, 223414 6757702 13, 223417 6757704 13, 223421 6757709 13, 223423 6757712 13, 223437 6757725 13, 223435 6757728 13, 223441 6757735 13, 223448 6757741 13, 223439 6757751 13, 223433 6757745 13, 223432 6757745 13, 223430 6757747 13, 223417 6757734 13, 223402 6757720 13, 223404 6757717 13, 223393 6757706 13)) ");
        // TODO : here we set Z to 0 to go back to previous test behavior, verify this is intended
        polygon = ST_UpdateZ.convert(polygon, 0.0);
        profileBuilder.addBuilding(polygon, -1);

        cellEnvelope.expandToInclude(source);
        cellEnvelope.expandToInclude(receiver);
        cellEnvelope.expandBy(1200);

        profileBuilder.finishFeeding();

        Scene processData = new Scene(profileBuilder);
        // new ArrayList<>(), manager, sourcesIndex, srclst, new ArrayList<>(), new ArrayList<>(), 0, 99, 1000,1000,0,0,new double[0],0,0,new EmptyProgressVisitor(), new ArrayList<>(), true

        PathFinder computeRays = new PathFinder(processData);

        List<Coordinate> ray = computeRays.computeSideHull(false, receiver, source);
        assertFalse(ray.isEmpty());
    }

    @Test
    public void testMegaHeight() {
        // create cut profile

        CutProfile cutProfile = new CutProfile();
        cutProfile.cutPoints.add(new CutPointSource(new Coordinate(843938.5179467835, 6519642.72565055, 0.05)));
        cutProfile.cutPoints.add(new CutPointWall(13489, new Coordinate(844060.5664716291, 6519616.108346815, 1649.0),
                new LineSegment(new Coordinate(844062.998140139, 6519613.740667035, 1649.0),
                                new Coordinate(844060.4359994413, 6519616.235385661, 1649.0)),
                Arrays.asList(0.1, 0.1, 0.1, 0.1, 0.1, 0.1, 0.1, 0.1)));
        cutProfile.cutPoints.add(new CutPointWall(13482, new Coordinate(844086.1833603203, 6519610.521613932, 1649.0),
                new LineSegment(new Coordinate(844086.6283247864, 6519610.685363031, 1649.0),
                                new Coordinate(844083.275146627, 6519609.451377079, 1649.0)),
                Arrays.asList(0.1, 0.1, 0.1, 0.1, 0.1, 0.1, 0.1, 0.1)));
        cutProfile.cutPoints.add(new CutPointReceiver(new Coordinate(844089.2305787631, 6519609.85705253, 4.0)));
        cutProfile.hasBuildingIntersection = true;

        List<Coordinate> pts2d = cutProfile.computePts2D(true);
        for(Coordinate pt : pts2d) {
            assertFalse(Double.isNaN(pt.y));
        }
    }


    /**
     * Test regression on https://github.com/Universite-Gustave-Eiffel/NoiseModelling/issues/1031
     *
     * @throws ParseException
     */
    @Test
    public void TestHullRegression() throws ParseException {
        GeometryFactory factory = new GeometryFactory();
        WKTReader wktReader = new WKTReader(factory);
        //Scene dimension
        //Envelope cellEnvelope = new Envelope(new Coordinate(0, 0, 0.), new Coordinate(20, 15, 0.));
        //Create obstruction test object
        ProfileBuilder profileBuilder = new ProfileBuilder();
        profileBuilder.addBuilding(wktReader.read("POLYGON((5 6 4, 4 5 4, 7 5 4, 7 8 4, 4 8 4, 5 7 4, 5 6 4))"), -1);
        profileBuilder.finishFeeding();

        Scene processData = new Scene(profileBuilder);
        PathFinder computeRays = new PathFinder(processData);

        // Right hull length is 6.68m
        // Left hull length is 7.08m
        // We reject left hull with max src dist
        computeRays.getData().maxSrcDist = 6.8;

        Coordinate p1 = new Coordinate(5.643, 8.912, 1.6);
        Coordinate p2 = new Coordinate(5.610, 3.531, 1.6);
        // Top down
        List<Coordinate> ray = computeRays.computeSideHull(true, p1, p2);
        assertEquals(4, ray.size());
        assertEquals(p1, ray.getFirst());
        assertEquals(p2, ray.getLast());

        ray = computeRays.computeSideHull(false, p1, p2);
        assertTrue(ray.isEmpty());

        // Down top
        ray = computeRays.computeSideHull(true, p2, p1);
        assertTrue(ray.isEmpty());

        ray = computeRays.computeSideHull(false, p2, p1);
        assertEquals(4, ray.size());
        assertEquals(p2, ray.getFirst());
        assertEquals(p1, ray.getLast());

    }
}