/**
 * NoiseModelling is a library capable of producing noise maps. It can be freely used either for research and education, as well as by experts in a professional use.
 * <p>
 * NoiseModelling is distributed under GPL 3 license. You can read a copy of this License in the file LICENCE provided with this software.
 * <p>
 * Official webpage : http://noise-planet.org/noisemodelling.html
 * Contact: contact@noise-planet.org
 */

package org.noise_planet.noisemodelling.pathfinder;

import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.*;
import org.locationtech.jts.io.ParseException;
import org.locationtech.jts.io.WKTReader;
import org.noise_planet.noisemodelling.pathfinder.profilebuilder.Building;
import org.noise_planet.noisemodelling.pathfinder.path.Scene;
import org.noise_planet.noisemodelling.pathfinder.profilebuilder.CutPoint;
import org.noise_planet.noisemodelling.pathfinder.profilebuilder.CutPointGroundEffect;
import org.noise_planet.noisemodelling.pathfinder.profilebuilder.CutPointWall;
import org.noise_planet.noisemodelling.pathfinder.profilebuilder.CutProfile;
import org.noise_planet.noisemodelling.pathfinder.profilebuilder.ProfileBuilder;
import org.noise_planet.noisemodelling.pathfinder.profilebuilder.Wall;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.noise_planet.noisemodelling.pathfinder.PathFinderTest.assertZProfil;

/**
 * Test class dedicated to {@link ProfileBuilder}.
 */
public class ProfileBuilderTest {

    /** JTS WKT reader. */
    private static final WKTReader READER = new WKTReader();
    /** Delta value. */
    private static final double DELTA = 1e-8;
    private Logger logger = LoggerFactory.getLogger(ProfileBuilderTest.class);

    /**
     * Test the building adding to a {@link ProfileBuilder}.
     * Polygons are normalized according to ISO, outer ring must be CCW and inner rings are CW
     * @throws ParseException JTS WKT parsing exception.
     */
    @Test
    public void buildingAddingTest() throws ParseException {
        ProfileBuilder profileBuilder = new ProfileBuilder(3, 3, 3, 2);
        profileBuilder.addBuilding(READER.read("POLYGON((1 1 10,5 1 10,5 5 10,1 5 10,1 1 10))"), -1);
        profileBuilder.addBuilding(READER.read("POLYGON((10 10 23,15 10 23,15 15 23,10 15 23,10 10 23))"), -1);
        profileBuilder.addBuilding(READER.read("POLYGON((6 8 56,8 10 56,8 4 56,6 8 56))"), -1);

        profileBuilder.finishFeeding();

        List<Building> list = profileBuilder.getBuildings();
        assertEquals(3, list.size());
        assertEquals("POLYGON ((1 1, 1 5, 5 5, 5 1, 1 1))", list.get(0).getGeometry().toText());
        assertEquals(10, list.get(0).getGeometry().getCoordinate().z, 0);
        assertEquals("POLYGON ((10 10, 10 15, 15 15, 15 10, 10 10))", list.get(1).getGeometry().toText());
        assertEquals(23, list.get(1).getGeometry().getCoordinate().z, 0);
        assertEquals("POLYGON ((6 8, 8 10, 8 4, 6 8))", list.get(2).getGeometry().toText());
        assertEquals(56, list.get(2).getGeometry().getCoordinate().z, 0);
    }

    /**
     * Test that we can't add more buildings after the profileBuilder is initialized.
     * A java.lang.UnsupportedOperationException is expected to be thrown
     * @throws ParseException JTS WKT parsing exception.
     */
    @Test

    public void finishBuildingFeedingTest() throws ParseException {
        ProfileBuilder profileBuilder = new ProfileBuilder(3, 3, 3, 2);
        profileBuilder.addBuilding(READER.read("POLYGON((1 1 10,5 1 10,5 5 10,1 5 10,1 1 10))"), -1);
        assertNotNull(profileBuilder.finishFeeding());
        assertThrows(UnsupportedOperationException.class, () -> {
            profileBuilder.addBuilding(READER.read("POLYGON((10 10 23,15 10 23,15 15 23,10 15 23,10 10 23))"), -1);
        });
    }

    /**
     * Test the topographic adding to a {@link ProfileBuilder}.
     * @throws ParseException JTS WKT parsing exception.
     */
    @Test
    public void topoAddingTest() throws ParseException {
        ProfileBuilder profileBuilder = new ProfileBuilder(3, 3, 3, 2);
        profileBuilder.addTopographicLine((LineString) READER.read("LINESTRING (4 1 1.5, 5 7 1.0, 8 9 1.5)"));
        profileBuilder.addTopographicPoint(new Coordinate(7, 9, 2.5));
        profileBuilder.addTopographicPoint(new Coordinate(2, 4, 2.5));
        profileBuilder.addTopographicPoint(new Coordinate(6, 1, 3.0));
        profileBuilder.addTopographicPoint(new Coordinate(4, 4, 3.0));
        profileBuilder.addTopographicPoint(new Coordinate(2, 5, 3.0));
        profileBuilder.addTopographicPoint(new Coordinate(1, 9, 2.0));
        profileBuilder.addTopographicPoint(new Coordinate(8, 2, 2.0));
        profileBuilder.finishFeeding();

        assertEquals(11, profileBuilder.getTriangles().size());
    }

    /**
     * Test the finish of {@link ProfileBuilder} feeding.
     * @throws ParseException JTS WKT parsing exception.
     */
    @Test
    public void topoBuildingFeedingTest() throws ParseException {
        ProfileBuilder profileBuilder = new ProfileBuilder(3, 3, 3, 2);
        profileBuilder.addTopographicLine((LineString) READER.read("LINESTRING (4 1 1.5, 5 7 1.0, 8 9 1.5)"));
        profileBuilder.addTopographicPoint(new Coordinate(7, 9, 2.5));
        profileBuilder.addTopographicPoint(new Coordinate(2, 4, 2.5));
        profileBuilder.addTopographicPoint(new Coordinate(6, 1, 3.0));
        assertNotNull(profileBuilder.finishFeeding());
        profileBuilder.addTopographicPoint(new Coordinate(4, 4, 3.0));
        profileBuilder.addTopographicPoint(new Coordinate(2, 5, 3.0));
        profileBuilder.addTopographicPoint(new Coordinate(1, 9, 2.0));
        profileBuilder.addTopographicPoint(new Coordinate(8, 2, 2.0));

        assertEquals(4, profileBuilder.getTriangles().size());
    }


    /**
     * Test the topographic cut profile generation.
     * @throws ParseException JTS WKT parsing exception.
     */
    @Test
    public void topoCutProfileTest() throws ParseException {
        ProfileBuilder profileBuilder = new ProfileBuilder(3, 3, 3, 2);
        profileBuilder.addTopographicLine((LineString) READER.read("LINESTRING (4 1 1.5, 5 7 1.0, 8 9 1.5)"));
        profileBuilder.addTopographicPoint(new Coordinate(7, 9, 2.5));
        profileBuilder.addTopographicPoint(new Coordinate(2, 4, 2.5));
        profileBuilder.addTopographicPoint(new Coordinate(6, 1, 3.0));
        profileBuilder.addTopographicPoint(new Coordinate(4, 4, 3.0));
        profileBuilder.addTopographicPoint(new Coordinate(2, 5, 3.0));
        profileBuilder.addTopographicPoint(new Coordinate(1, 9, 2.0));
        profileBuilder.addTopographicPoint(new Coordinate(8, 2, 2.0));
        profileBuilder.finishFeeding();

        CutProfile profile = profileBuilder.getProfile(new Coordinate(0, 1, 0.1), new Coordinate(8, 10, 0.3));
        List<CutPoint> pts = profile.cutPoints;
        assertEquals(0.0, pts.get(0).getCoordinate().x, DELTA);
        assertEquals(1.0, pts.get(0).getCoordinate().y, DELTA);
        assertEquals(0.1, pts.get(0).getCoordinate().z, DELTA);
        assertEquals(8.0, pts.get(pts.size() - 1).getCoordinate().x, DELTA);
        assertEquals(10.0, pts.get(pts.size() - 1).getCoordinate().y, DELTA);
        assertEquals(0.3, pts.get(pts.size() - 1).getCoordinate().z, DELTA);
    }

    /**
     * A line that follows a DEM triangle edge and crosses its vertices must keep its length
     * and all the ground elevation points. Navigation used to go back and forth along the
     * edge, producing a zigzag profile and over-estimated line source power (issue #1093).
     */
    @Test
    public void demLineSourceOnTriangleEdgeTest() {
        ProfileBuilder profileBuilder = new ProfileBuilder();
        for (int x = -40; x <= 40; x += 20) {
            for (int y = -40; y <= 40; y += 20) {
                profileBuilder.addTopographicPoint(new Coordinate(x, y, 0.01 * x * x));
            }
        }
        profileBuilder.finishFeeding();
        LineString source = new GeometryFactory().createLineString(new Coordinate[]{
                new Coordinate(-30, 0, 0.05), new Coordinate(30, 0, 0.05)});
        LineString split = profileBuilder.splitGeometryLineToDem(source, ProfileBuilder.MILLIMETER);
        assertEquals(source.getLength(), split.getLength(), DELTA);
        double[] expectedZ = {10.05, 4.05, 0.05, 4.05, 10.05};
        assertEquals(expectedZ.length, split.getNumPoints());
        for (int i = 0; i < split.getNumPoints(); i++) {
            assertEquals(expectedZ[i], split.getCoordinateN(i).z, DELTA);
            if (i > 0) {
                assertTrue(split.getCoordinateN(i).x > split.getCoordinateN(i - 1).x);
            }
        }
    }

    /**
     * A line starting outside the DEM must keep all the ground elevation points once it
     * enters the triangulation, and must not stop on the DEM boundary.
     */
    @Test
    public void demLineSourceFromOutsideTest() {
        ProfileBuilder profileBuilder = new ProfileBuilder();
        for (int x = -40; x <= 40; x += 20) {
            for (int y = -40; y <= 40; y += 20) {
                profileBuilder.addTopographicPoint(new Coordinate(x, y, 0.01 * (x * x + y * y)));
            }
        }
        profileBuilder.finishFeeding();
        LineString source = new GeometryFactory().createLineString(new Coordinate[]{
                new Coordinate(-100, 7, 0.05), new Coordinate(100, 7, 0.05)});
        LineString split = profileBuilder.splitGeometryLineToDem(source, ProfileBuilder.MILLIMETER);
        assertEquals(source.getLength(), split.getLength(), DELTA);
        assertEquals(6, split.getNumPoints());
        assertEquals(1.45, split.getCoordinateN(3).z, DELTA);
    }

    /**
     * Test the ground adding to a {@link ProfileBuilder}.
     * @throws ParseException JTS WKT parsing exception.
     */
    @Test
    public void groundAddingTest() throws ParseException {
        ProfileBuilder profileBuilder = new ProfileBuilder(3, 3, 3, 2);
        profileBuilder.addGroundEffect(READER.read("POLYGON((-1 7, -0.5 8, 0 8.5, 1 9, 1.5 7, 2 6, 2.5 7, 3 9, 5.5 8.5, 7 7, 7 6, 5 5, 5 4, 4 2, 2 3, 1 5, 0 6, -1 7))"), 0.5);
        profileBuilder.addGroundEffect(READER.read("POLYGON((8 1, 7 2, 7 4.5, 8 5, 9 4.5, 10 3.5, 9.5 2, 8 1))"), 0.25);
        profileBuilder.finishFeeding();

        assertEquals(2, profileBuilder.getGroundEffects().size());
    }

    /**
     * Test the finish of {@link ProfileBuilder} feeding.
     * @throws ParseException JTS WKT parsing exception.
     */
    @Test
    public void groundBuildingFeedingTest() throws ParseException {
        ProfileBuilder profileBuilder = new ProfileBuilder(3, 3, 3, 2);
        profileBuilder.addGroundEffect(READER.read("POLYGON((-1 7, -0.5 8, 0 8.5, 1 9, 1.5 7, 2 6, 2.5 7, 3 9, 5.5 8.5, 7 7, 7 6, 5 5, 5 4, 4 2, 2 3, 1 5, 0 6, -1 7))"), 0.5);
        assertNotNull(profileBuilder.finishFeeding());
        profileBuilder.addGroundEffect(READER.read("POLYGON((8 1, 7 2, 7 4.5, 8 5, 9 4.5, 10 3.5, 9.5 2, 8 1))"), 0.25);

        assertEquals(1, profileBuilder.getGroundEffects().size());
    }

    /**
     * Test the ground cut profile generation.
     * @throws ParseException JTS WKT parsing exception.
     */
    @Test
    public void groundCutProfileTest() throws ParseException {
        ProfileBuilder profileBuilder = new ProfileBuilder(3, 3, 3, 2);
        profileBuilder.addGroundEffect(READER.read("POLYGON((-1 7, -0.5 8, 0 8.5, 1 9, 1.5 7, 2 6, 2.5 7, 3 9, 5.5 8.5, 7 7, 7 6, 5 5, 5 4, 4 2, 2 3, 1 5, 0 6, -1 7))"), 0.5);
        profileBuilder.addGroundEffect(READER.read("POLYGON((8 1, 7 2, 7 4.5, 8 5, 9 4.5, 10 3.5, 9.5 2, 8 1))"), 0.25);
        profileBuilder.finishFeeding();

        CutProfile profile = profileBuilder.getProfile(new Coordinate(0, 1, 0.1), new Coordinate(8, 10, 0.3));
        List<CutPoint> pts = profile.cutPoints;
        assertEquals(4, pts.size());
        assertEquals(0.0, pts.get(0).getCoordinate().x, DELTA);
        assertEquals(1.0, pts.get(0).getCoordinate().y, DELTA);
        assertEquals(0.1, pts.get(0).getCoordinate().z, DELTA);
        assertEquals(8.0, pts.get(3).getCoordinate().x, DELTA);
        assertEquals(10.0, pts.get(3).getCoordinate().y, DELTA);
        assertEquals(0.3, pts.get(3).getCoordinate().z, DELTA);
    }



    /**
     * Test the cut profile generation.
     * @throws ParseException JTS WKT parsing exception.
     */
    @Test
    public void allCutProfileTest() throws Exception {
        ProfileBuilder profileBuilder = new ProfileBuilder(3, 3, 3, 2);

        profileBuilder.addBuilding(READER.read("POLYGON((2 2 10, 1 3 15, 2 4 10, 3 3 12, 2 2 10))"), 10);
        profileBuilder.addBuilding(READER.read("POLYGON((4.5 7 3.3, 4.5 8.5 3.3, 6.5 8.5 3.3, 4.5 7 3.3))"));
        profileBuilder.addBuilding(READER.read("POLYGON((7 6 5.6, 10 6 5.6, 10 2 5.6, 7 2 5.6, 7 6 5.6))"));

        profileBuilder.addTopographicLine((LineString) READER.read("LINESTRING (4 1 1.5, 5 7 1.0, 8 9 1.5)"));
        profileBuilder.addTopographicPoint(new Coordinate(7, 9, 2.5));
        profileBuilder.addTopographicPoint(new Coordinate(2, 4, 2.5));
        profileBuilder.addTopographicPoint(new Coordinate(6, 1, 3.0));
        profileBuilder.addTopographicPoint(new Coordinate(4, 4, 3.0));
        profileBuilder.addTopographicPoint(new Coordinate(2, 5, 3.0));
        profileBuilder.addTopographicPoint(new Coordinate(1, 9, 2.0));
        profileBuilder.addTopographicPoint(new Coordinate(8, 2, 2.0));

        profileBuilder.addGroundEffect(READER.read("POLYGON((-1 -1, -1 2, 2 2, 2 -1, -1 -1))"), 0.6);
        profileBuilder.addGroundEffect(READER.read("POLYGON((-1 7, -0.5 8, 0 8.5, 1 9, 1.5 7, 2 6, 2.5 7, 3 9, 5.5 8.5, 7 7, 7 6, 5 5, 5 4, 4 2, 2 3, 1 5, 0 6, -1 7))"), 0.5);
        profileBuilder.addGroundEffect(READER.read("POLYGON((8 1, 7 2, 7 4.5, 8 5, 9 4.5, 10 3.5, 9.5 2, 8 1))"), 0.25);
        profileBuilder.finishFeeding();

        CutProfile profile = profileBuilder.getProfile(new Coordinate(0, 1, 0.1), new Coordinate(8, 10, 0.3));

        List<CutPoint> pts = profile.cutPoints;
        assertEquals(0.0, pts.get(0).getCoordinate().x, DELTA);
        assertEquals(1.0, pts.get(0).getCoordinate().y, DELTA);
        assertEquals(0.1, pts.get(0).getCoordinate().z, DELTA);
        assertEquals(8.0, pts.get(pts.size() - 1).getCoordinate().x, DELTA);
        assertEquals(10.0, pts.get(pts.size() - 1).getCoordinate().y, DELTA);
        assertEquals(0.3, pts.get(pts.size() - 1).getCoordinate().z, DELTA);

    }

    @Test
    public void testProfileTopographicGroundEffectWall() throws Exception {

        //Profile building
        ProfileBuilder profileBuilder = new ProfileBuilder()
                //Ground effects
                .addGroundEffect(0.0, 50.0, -20.0, 80.0, 0.9)
                .addGroundEffect(50.0, 150.0, -20.0, 80.0, 0.5)
                .addGroundEffect(150.0, 225.0, -20.0, 80.0, 0.2)
                //Topography
                .addTopographicLine(0, 80, 0, 225, 80, 0)
                .addTopographicLine(225, 80, 0, 225, -20, 0)
                .addTopographicLine(225, -20, 0, 0, -20, 0)
                .addTopographicLine(0, -20, 0, 0, 80, 0)
                .addTopographicLine(120, -20, 0, 120, 80, 0)
                .addTopographicLine(185, -5, 10, 205, -5, 10)
                .addTopographicLine(205, -5, 10, 205, 75, 10)
                .addTopographicLine(205, 75, 10, 185, 75, 10)
                .addTopographicLine(185, 75, 10, 185, -5, 10)
                // Add building
                .addWall(new Coordinate[]{
                                new Coordinate(175, 50, 17),
                                new Coordinate(190, 10, 14)},
                        1)
                .finishFeeding();

        Coordinate receiver = new Coordinate(200, 50, 14);
        Coordinate source = new Coordinate(10, 10, 1);
        CutProfile cutProfile = profileBuilder.getProfile(source, receiver, 0, false);
        assertEquals(7, cutProfile.cutPoints.size());
        PathFinderTest.assert3DCoordinateEquals("", new Coordinate(10, 10, 1), cutProfile.cutPoints.get(0).getCoordinate(), 0.01);
        PathFinderTest.assert3DCoordinateEquals("", new Coordinate(50, 18.421, 0), cutProfile.cutPoints.get(1).getCoordinate(), 0.01);
        PathFinderTest.assert3DCoordinateEquals("", new Coordinate(120, 33.158, 0), cutProfile.cutPoints.get(2).getCoordinate(), 0.01);
        PathFinderTest.assert3DCoordinateEquals("", new Coordinate(150, 39.474, 4.616), cutProfile.cutPoints.get(3).getCoordinate(), 0.01);
        PathFinderTest.assert3DCoordinateEquals("", new Coordinate(176.83, 45.122, 16.634), cutProfile.cutPoints.get(4).getCoordinate(), 0.01);
        PathFinderTest.assert3DCoordinateEquals("", new Coordinate(185, 46.842, 10), cutProfile.cutPoints.get(5).getCoordinate(), 0.01);
        PathFinderTest.assert3DCoordinateEquals("", new Coordinate(200, 50, 14), cutProfile.cutPoints.get(6).getCoordinate(), 0.01);
    }

    @Test
    public void testRelativeSourceLineProjection() throws ParseException {
        ProfileBuilder profileBuilder = new ProfileBuilder();
        PathFinderTest.addTopographicTC5Model(profileBuilder);
        profileBuilder.finishFeeding();
        Scene scene = new Scene(profileBuilder);
        WKTReader wktReader = new WKTReader();
        Geometry geometry = wktReader.read("MultiLineStringZ ((10 10 1, 200 50 1))");
        scene.addSource(1L, profileBuilder.makeGeometryRelativeZToAbsolute(geometry, false));
        assertEquals(2, geometry.getNumPoints());
        // The source line should now be made of 4 points (2 points being created by the elevated DEM)
        assertEquals(4, scene.sourceGeometries.get(0).getNumPoints());
        List<Coordinate> expectedProfile = Arrays.asList(
                new Coordinate(10.0, 10.0, 1.0),
                new Coordinate(120.0, 33.16, 1.0),
                new Coordinate(185.0, 46.84, 11.0),
                new Coordinate(200.0, 50.0, 11.0));
        assertZProfil(expectedProfile, Arrays.asList(scene.sourceGeometries.get(0).getCoordinates()));
    }


    @Test
    public void test2DGroundProfile() {

        //Profile building (from TC15)
        ProfileBuilder profileBuilder = new ProfileBuilder()
                .addBuilding(new Coordinate[]{
                        new Coordinate(55.0, 5.0, 8),
                        new Coordinate(65.0, 5.0, 8),
                        new Coordinate(65.0, 15.0, 8),
                        new Coordinate(55.0, 15.0, 8),
                })
                .addBuilding(new Coordinate[]{
                        new Coordinate(70.0, 14.5, 12),
                        new Coordinate(80.0, 10.2, 12),
                        new Coordinate(80.0, 20.2, 12),
                })
                .addBuilding(new Coordinate[]{
                        new Coordinate(90.1, 19.5, 10),
                        new Coordinate(93.3, 17.8, 10),
                        new Coordinate(87.3, 6.6, 10),
                        new Coordinate(84.1, 8.3, 10),
                });
        profileBuilder.addGroundEffect(0, 100, 0.0, 150, 0.5);
        profileBuilder.finishFeeding();

        CutProfile cutProfile = profileBuilder.getProfile(new Coordinate(50,10,1), new Coordinate(100, 15, 5));

        assertEquals(9, cutProfile.cutPoints.size());

        List<Integer> index = new ArrayList<>(cutProfile.cutPoints.size());
        List<Coordinate> zProfile = cutProfile.computePts2DGround(index);

        assertEquals(cutProfile.cutPoints.size(), index.size());

        /* Table 148 */
        List<Coordinate> expectedZProfile = new ArrayList<>();
        expectedZProfile.add(new Coordinate(0.00, 0.00));
        expectedZProfile.add(new Coordinate(5.02, 0.00));
        expectedZProfile.add(new Coordinate(5.02, 8.00));
        expectedZProfile.add(new Coordinate(15.07, 8.0));
        expectedZProfile.add(new Coordinate(15.08, 0.0));
        expectedZProfile.add(new Coordinate(24.81, 0.0));
        expectedZProfile.add(new Coordinate(24.81, 12.0));
        expectedZProfile.add(new Coordinate(30.15, 12.0));
        expectedZProfile.add(new Coordinate(30.15, 0.00));
        expectedZProfile.add(new Coordinate(37.19, 0.0));
        expectedZProfile.add(new Coordinate(37.19, 10.0));
        expectedZProfile.add(new Coordinate(41.52, 10.0));
        expectedZProfile.add(new Coordinate(41.52, 0.0));
        expectedZProfile.add(new Coordinate(50.25, 0.0));

        //Assertion
        assertZProfil(expectedZProfile, zProfile);

        assertArrayEquals(new int[]{0, 2, 4, 6, 8, 10, 12, 12, 13},
                index.stream().mapToInt(Integer::intValue).toArray());


    }

    /**
     * A smooth hill sampled on a fine grid must stay in the cut profile: each DEM point is close to the chord of
     * its raw neighbours, but the hill as a whole rises 10 m above the source and the receiver ground.
     */
    @Test
    public void testSmoothFineDemKeepsHill() {
        for (double step : new double[]{1, 2, 5}) {
            ProfileBuilder profileBuilder = new ProfileBuilder();
            for (double x = 0; x <= 200 + 1e-9; x += step) {
                for (double y = 0; y <= 20 + 1e-9; y += step) {
                    profileBuilder.addTopographicPoint(new Coordinate(x, y, 10 - 0.001 * (x - 100) * (x - 100)));
                }
            }
            profileBuilder.finishFeeding();
            Coordinate source = new Coordinate(0.5, 10.3, 0.05 + profileBuilder.getZGround(new Coordinate(0.5, 10.3)));
            Coordinate receiver = new Coordinate(199.5, 10.3, 4 + profileBuilder.getZGround(new Coordinate(199.5, 10.3)));
            CutProfile cutProfile = profileBuilder.getProfile(source, receiver, 0, false);
            double maxZGround = cutProfile.cutPoints.stream().mapToDouble(cutPoint -> cutPoint.zGround).max().orElseThrow();
            assertEquals(10.0, maxZGround, 0.1, "DEM step " + step + " m");
        }
    }

    /**
     * Regression test: a C-shaped building (notch open to the north) with a courtyard in its east arm must not
     * produce a phantom wall joining the outer ring to the courtyard, which used to cross the open notch.
     * {@link ProfileBuilder#finishFeeding()} builds walls ring by ring so that {@code getCoordinates()} does not
     * join the last point of a ring to the first point of the next one (issue #1068).
     */
    @Test
    public void courtyardPhantomWallTest() throws Exception {
        Polygon building = (Polygon) READER.read(
                "POLYGON ((0 0, 50 0, 50 50, 35 50, 35 15, 15 15, 15 50, 0 50, 0 0), " +
                        "(40 30, 45 30, 45 45, 40 45, 40 30))");
        for (Coordinate c : building.getCoordinates()) {
            c.setZ(10);
        }
        building.geometryChanged();

        ProfileBuilder pb = new ProfileBuilder();
        pb.addBuilding(new Building(building, Collections.emptyList(), 1));
        pb.finishFeeding();

        // 8 outer walls + 4 courtyard walls, no phantom wall joining rings
        List<Wall> walls = pb.getWallsIn(new Envelope(-10, 60, -10, 60));
        assertEquals(12, walls.size());

        // The profile through the notch (open space) must not be blocked by a phantom wall
        CutProfile profile = pb.getProfile(new Coordinate(27, 16, 1), new Coordinate(27, 45, 1), 0, false);
        assertFalse(profile.hasBuildingIntersection);
        for (CutPoint cutPoint : profile.cutPoints) {
            assertFalse(cutPoint instanceof CutPointWall,
                    "Unexpected wall crossing the open notch: " + cutPoint.getCoordinate());
        }
    }

    /**
     * Regression test: a ground effect polygon with a hole must not produce a phantom
     * {@link org.noise_planet.noisemodelling.pathfinder.profilebuilder.GroundLine}
     * joining the exterior ring to the hole, which used to add a spurious ground effect transition across
     * otherwise homogeneous ground. {@link ProfileBuilder#finishFeeding()} builds ground effect line segments
     * ring by ring so that {@code getCoordinates()} does not join the last point of a ring to the first point
     * of the next one (issue #1068).
     */
    @Test
    public void groundEffectHolePhantomWallTest() throws Exception {
        // Exterior ring (0,0)-(50,50) with a hole (15,15)-(35,35). The old code joined the exterior ring's
        // last point (0 0) to the hole's first point (15 15), producing the phantom line LINESTRING (0 0, 15 15).
        Polygon ground = (Polygon) READER.read(
                "POLYGON ((0 0, 50 0, 50 50, 0 50, 0 0), (15 15, 15 35, 35 35, 35 15, 15 15))");

        ProfileBuilder pb = new ProfileBuilder();
        pb.addGroundEffect(ground, 0.5);
        pb.finishFeeding();

        // This profile lies entirely inside the ground effect (between the exterior ring and the hole) and
        // crosses the phantom line at (7,7). With the fix it must not see any spurious ground effect boundary.
        CutProfile profile = pb.getProfile(new Coordinate(2, 7, 0.1), new Coordinate(12, 7, 0.1), 0.0, false);
        assertFalse(profile.hasBuildingIntersection);
        for (CutPoint cutPoint : profile.cutPoints) {
            assertFalse(cutPoint instanceof CutPointGroundEffect,
                    "Unexpected ground effect transition crossing homogeneous ground at " + cutPoint.getCoordinate());
        }
    }
}
