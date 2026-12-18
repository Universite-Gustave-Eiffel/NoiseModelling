package org.noise_planet.noisemodelling.propagation;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.noise_planet.noisemodelling.pathfinder.profilebuilder.CutProfile;
import org.noise_planet.noisemodelling.propagation.harmonoise.HarmonoiseGroundProfile;
import org.noise_planet.noisemodelling.pathfinder.profilebuilder.ProfileBuilder;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class HarmonoiseGroundProfileTest {
    private static HarmonoiseGroundProfile profile;
    private static Coordinate[] projections;

    @BeforeAll
    public static void setUp() throws IOException {
        //Get test data
        URL url = HarmonoiseGroundProfileTest.class.getResource("harmonoise/testProfile.json");
        CutProfile cutProfile;
        Assertions.assertNotNull(url);
        try(InputStream inputStream = url.openStream()) {
            ObjectMapper mapper = new ObjectMapper();
            cutProfile = mapper.readValue(inputStream, CutProfile.class);
        } catch (IOException e) {
            throw new IOException(e);
        }
        // Create ground profile
        profile = new HarmonoiseGroundProfile(cutProfile);
        // Projection of the vertices on the line passing through the third segment
        projections = new Coordinate[] {
                new Coordinate(2, -1),
                new Coordinate(4, 0),
                new Coordinate(6,1),
                new Coordinate(8,2),
                new Coordinate(10,3),
                new Coordinate(14,5)
        };
    }

    @Test
    public void instantiationTest(){
        // Expected profile coordinates
        Coordinate[] expectedVertices = new Coordinate[] {
                new Coordinate(0,3),
                new Coordinate(5, -2),
                new Coordinate(6,1), // seg
                new Coordinate(8,2),
                new Coordinate(11,1),
                new Coordinate(13, 7)
        };
        for (int i = 0; i < expectedVertices.length; i++) {
            assertEquals(expectedVertices[i], profile.getVertex(i));
        }
    }

    @Test
    public void testSourceReceiverWallHeight(){
        //Profile building
        ProfileBuilder profileBuilder = new ProfileBuilder();
        // Add two square topographic points at altitude 10m and 5m around respectively the source
        // and the receiver and a wall at 25m from the source (all z are altitudes relative to sea level)
        profileBuilder
                .addWall(new Coordinate[]{
                        new Coordinate(25, -10, 20),
                        new Coordinate(25, 10, 20)
                }, -1)
                .addTopographicPoint(new Coordinate(-50, -50, 10))
                .addTopographicPoint(new Coordinate(50, -50, 10))
                .addTopographicPoint(new Coordinate(50, 50, 10))
                .addTopographicPoint(new Coordinate(-50, 50, 10))
                .addTopographicPoint(new Coordinate(51, 50, 5))
                .addTopographicPoint(new Coordinate(150, 50, 5))
                .addTopographicPoint(new Coordinate(150, -50, 5))
                .addTopographicPoint(new Coordinate(51, -50, 5))
                .finishFeeding();
        //Propagation data building
        Coordinate source = new Coordinate(0, 0, 12);
        Coordinate receiver = new Coordinate(100, 0, 8);
        CutProfile cutProfile = profileBuilder.getProfile(source, receiver);
        HarmonoiseGroundProfile harmonoiseProfile = new HarmonoiseGroundProfile(cutProfile, 0.01, 0.2, 0, 340);
        assertEquals(2, harmonoiseProfile.getVertex(0).getY() - harmonoiseProfile.getGroundVertex(0).getY());
        assertEquals(3, harmonoiseProfile.getVertex(harmonoiseProfile.getNVertices()-1).getY()
                - harmonoiseProfile.getGroundVertex(harmonoiseProfile.getNVertices()-1).getY());
        assertEquals(10, harmonoiseProfile.getVertex(2).getY() - harmonoiseProfile.getGroundVertex(1).getY());
    }

    @Test
    public void getImageVertexTest(){
        // Image of vertices wrt third segment
        Coordinate[] expectedImages = new Coordinate[] {
                new Coordinate(4,-5),
                new Coordinate(3, 2),
                new Coordinate(6,1), // seg
                new Coordinate(8,2),
                new Coordinate(9,5),
                new Coordinate(15, 3)
        };
        for (int i = 0; i < expectedImages.length; i++) {
            assertEquals(expectedImages[i], profile.getImageVertex(i,2));
        }
        // Image of source wrt first segment
        assertEquals(new Coordinate(0,-7), profile.getImageVertex(0,0));
        // Image of receiver wrt last segment
        assertEquals(new Coordinate(13,-5),
                profile.getImageVertex(profile.getNVertices()-1, profile.getNVertices()-2));
    }

    @Test
    public void getLocalAbscissaTest(){
        // Input data
        double d;
        // Test profile
        for (int i = 0; i < profile.getNVertices(); i++) {
             d = profile.getLocalAbscissa(i,2, 0);
            assertEquals(projections[0].distance(projections[i]), d, 0.001);
        }
        // Test side effects - source = first point of the segment
        int i = 4;
        d = profile.getLocalAbscissa(i,2, 2);
        assertEquals(profile.getVertex(2).distance(projections[i]), d);
        // ordinate of source wrt to first segment
        assertEquals(0, profile.getLocalAbscissa(0,0, 0));
        // ordinate of receiver wrt to last segment
        assertEquals(2,
                profile.getLocalAbscissa(profile.getNVertices()-1, profile.getNVertices()-2, profile.getNVertices()-2), 0.001);
    }

    @Test
    public void getLocalOrdinateTest(){
        // Input data
        int[] signs = new int[]{1, -1, 1, 1, -1, 1};
        double h;
        // Test
        for (int i = 0; i < profile.getNVertices(); i++) {
            h = profile.getLocalOrdinate(i,2);
            assertEquals(signs[i] * Math.sqrt(
                    Math.pow(projections[i].getX()-profile.getVertex(i).getX(),2)
                            + Math.pow(projections[i].getY()-profile.getVertex(i).getY(),2)
            ), h, 0.001);
        }
        // ordinate of source wrt to first segment
        assertEquals(5, profile.getLocalOrdinate(0,0));
        // ordinate of receiver wrt to last segment
        assertEquals(6, profile.getLocalOrdinate(profile.getNVertices()-1, profile.getNVertices()-2));
    }

    @Test
    public void getReflectionAngleTest() throws IllegalArgumentException {
        // Real source to real receiver through third segment
        double angle = profile.getReflexionAngle(2, 0, profile.getNVertices()-1);
        assertEquals(1.107, angle, 0.001);
        // Convex segment
        try {
            profile.getReflexionAngle(2, 1, profile.getNVertices() - 1);
        } catch (IllegalArgumentException e) {
            assertEquals("Reflexion angle cannot be computed for convex segments", e.getMessage());
        }
        // Real source to real receiver through first segment
        angle = profile.getReflexionAngle(0, 0, profile.getNVertices()-1);
        assertEquals(0.748, angle, 0.001);
        // Real source to real receiver through last segment
        angle = profile.getReflexionAngle(profile.getNVertices()-2, 0, profile.getNVertices()-1);
        assertEquals(1.019, angle, 0.001);
    }

    @Test
    public void isConvexSegmentTest(){
        boolean[] expected = new boolean[] {false, true, false, true, false};
        for (int i = 0; i < expected.length; i++) {
            assertEquals(expected[i], profile.isConvexSegment(i, 0, profile.getNVertices()-1));
        }
    }

    @Test
    public void computeRadiusTest() throws IOException {
        //Get specific test data
        URL url09 = HarmonoiseGroundProfileTest.class.getResource("harmonoise/case_09.json");
        CutProfile cutProfile09;
        Assertions.assertNotNull(url09);
        try(InputStream inputStream = url09.openStream()) {
            ObjectMapper mapper = new ObjectMapper();
            cutProfile09 = mapper.readValue(inputStream, CutProfile.class);
        } catch (IOException e) {
            throw new IOException(e);
        }
        // Create ground profile
        HarmonoiseGroundProfile profile09 = new HarmonoiseGroundProfile(cutProfile09);
        double radius = profile09.computeRadius(0, 1,340);
        assertEquals(0.177, 340 / radius, 0.001);
    }

    @Test
    public void testComputeRadiusZeroCurvature() throws IOException {
        //Get specific test data
        URL url09 = HarmonoiseGroundProfileTest.class.getResource("harmonoise/case_09.json");
        CutProfile cutProfile09;
        Assertions.assertNotNull(url09);
        try(InputStream inputStream = url09.openStream()) {
            ObjectMapper mapper = new ObjectMapper();
            cutProfile09 = mapper.readValue(inputStream, CutProfile.class);
        } catch (IOException e) {
            throw new IOException(e);
        }
        // Create ground profile
        HarmonoiseGroundProfile profile09 = new HarmonoiseGroundProfile(cutProfile09);
        double radius = profile09.computeRadius(0, -1,340);
        assertEquals(0.0, radius, 0.001);
    }


    /**
     * Compare the Cnossos and Harmonoise ground curvature implementations.
     * Note: both implementations yield similar results. The Cnossos implementation can be used on portion of profiles
     * while the Harmonoise one shall be used only on whole profiles (from zGround_source to zGround_receiver).
     */
    @Test
    public void testCompareGroundCurvature() {

        //Create obstruction test object
        ProfileBuilder builder = new ProfileBuilder();

        // Add building
        builder.addBuilding(new Coordinate[]{
                        new Coordinate(113, 10, 6),
                        new Coordinate(127, 16, 6),
                        new Coordinate(102, 70, 6),
                        new Coordinate(88, 64, 6)}, -1)

                .addBuilding(new Coordinate[]{
                        new Coordinate(176, 19, 10),
                        new Coordinate(164, 88, 10),
                        new Coordinate(184, 91, 10),
                        new Coordinate(196, 22, 10)}, -1)

                .addBuilding(new Coordinate[]{
                        new Coordinate(250, 70, 14),
                        new Coordinate(250, 180, 14),
                        new Coordinate(270, 180, 14),
                        new Coordinate(270, 70, 14)}, -1)

                .addBuilding(new Coordinate[]{
                        new Coordinate(332, 32, 10),
                        new Coordinate(348, 126, 10),
                        new Coordinate(361, 108, 10),
                        new Coordinate(349, 44, 10)}, -1)

                .addBuilding(new Coordinate[]{
                        new Coordinate(400, 5, 9),
                        new Coordinate(400, 85, 9),
                        new Coordinate(415, 85, 9),
                        new Coordinate(415, 5, 9)}, -1)

                .addBuilding(new Coordinate[]{
                        new Coordinate(444, 47, 12),
                        new Coordinate(436, 136, 12),
                        new Coordinate(516, 143, 12),
                        new Coordinate(521, 89, 12),
                        new Coordinate(506, 87, 12),
                        new Coordinate(502, 127, 12),
                        new Coordinate(452, 123, 12),
                        new Coordinate(459, 48, 12)}, -1)

                .addBuilding(new Coordinate[]{
                        new Coordinate(773, 12, 14),
                        new Coordinate(728, 90, 14),
                        new Coordinate(741, 98, 14),
                        new Coordinate(786, 20, 14)}, -1)

                .addBuilding(new Coordinate[]{
                        new Coordinate(972, 82, 8),
                        new Coordinate(979, 121, 8),
                        new Coordinate(993, 118, 8),
                        new Coordinate(986, 79, 8)}, -1)
                .addGroundEffect(-11, 1011, -300, 300, 0.5);

        // Generate profile
        builder.finishFeeding();
        Coordinate source = new Coordinate(0, 50, 4);
        Coordinate receiver = new Coordinate(1000, 100, 1);
        CutProfile cutProfile = builder.getProfile(source, receiver);

        // Get curved profile through Cnossos implementation (do not include ground points)
        List<Coordinate> cnossosProfile = cutProfile.computePts2D(true);
        // Get curved profile through Harmonoise implementation (includes ground points)
        double d = source.distance(receiver);
        double radius = Math.max(1000, 8 * d);
        HarmonoiseGroundProfile harmonoiseProfile = new HarmonoiseGroundProfile(cutProfile,
                0.01, 340/radius, 0, 340);
        // Compare
        double deltaY = harmonoiseProfile.getVertex(0).getY() - cutProfile.getCutPoints().getFirst().getCoordinate().getZ();
        for (int i = 1; i < cnossosProfile.size() - 1; i++)
            assertEquals(cnossosProfile.get(i).getY(), harmonoiseProfile.getVertex(2*i -1 + i%2).getY() - deltaY, 0.03);
    }

    @Test
    public void testExtractWallFlowResistivity(){
        //Profile building
        ProfileBuilder profileBuilder = new ProfileBuilder();
        profileBuilder
                .addWall(new Coordinate[]{
                        new Coordinate(-100, 0, 10),
                        new Coordinate(100, 0, 10)
                }, -1)
                .addGroundEffect(0, 60, -30, 30, 200)
                .finishFeeding();
        //Propagation data building
        Coordinate source = new Coordinate(30, -10, 2);
        Coordinate receiver = new Coordinate(30, 20, 2);
        CutProfile cutProfile = profileBuilder.getProfile(source, receiver);
        HarmonoiseGroundProfile harmonoiseProfile = new HarmonoiseGroundProfile(cutProfile);
        assertEquals(5, harmonoiseProfile.getNVertices());
        assertEquals(200, harmonoiseProfile.getFlowResistivity(0));
        assertEquals(1e6, harmonoiseProfile.getFlowResistivity(1));
        assertEquals(1e6, harmonoiseProfile.getFlowResistivity(2));
        assertEquals(200, harmonoiseProfile.getFlowResistivity(3));
    }

    @Test
    public void testExtractBuildingFlowResistivity(){
        //Profile building
        ProfileBuilder profileBuilder = new ProfileBuilder();
        profileBuilder
                .addBuilding(new Coordinate[]{
                        new Coordinate(20, 5, 9),
                        new Coordinate(20, -5, 9),
                        new Coordinate(40, -5, 9),
                        new Coordinate(40, 5, 9)}, -1)
                .addGroundEffect(0, 60, -30, 30, 200)
                .finishFeeding();
        //Propagation data building
        Coordinate source = new Coordinate(30, -10, 2);
        Coordinate receiver = new Coordinate(30, 20, 2);
        CutProfile cutProfile = profileBuilder.getProfile(source, receiver);
        HarmonoiseGroundProfile harmonoiseProfile = new HarmonoiseGroundProfile(cutProfile);
        assertEquals(6, harmonoiseProfile.getNVertices());
        assertEquals(200, harmonoiseProfile.getFlowResistivity(0));
        assertEquals(1e6, harmonoiseProfile.getFlowResistivity(1));
        assertEquals(1e6, harmonoiseProfile.getFlowResistivity(2));
        assertEquals(1e6, harmonoiseProfile.getFlowResistivity(3));
        assertEquals(200, harmonoiseProfile.getFlowResistivity(4));
    }

    @Test
    public void testRefine(){
        //Profile building
        ProfileBuilder profileBuilder = new ProfileBuilder();
        profileBuilder
                .addWall(new Coordinate[]{
                        new Coordinate(100, -20, 10),
                        new Coordinate(100, 20, 10)
                }, -1)
                .addGroundEffect(-50, 250, -30, 30, 200)
                .finishFeeding();
        Coordinate source = new Coordinate(0, 0, 2);
        Coordinate receiver = new Coordinate(200, 0, 3);
        CutProfile cutProfile = profileBuilder.getProfile(source, receiver);
        HarmonoiseGroundProfile harmonoiseProfile = new HarmonoiseGroundProfile(cutProfile, 1, 0.2, 0, 340);
        assertEquals(7, harmonoiseProfile.getNVertices());
        double[] expectedResistivity = new double[] {200.0, 200.0, 1000000.0, 1000000.0, 200.0, 200.0, 200.0};
        for (int i = 0; i < profile.getNVertices(); i++) {
            assertEquals(expectedResistivity[i], harmonoiseProfile.getFlowResistivity(i));
        }
    }
}
