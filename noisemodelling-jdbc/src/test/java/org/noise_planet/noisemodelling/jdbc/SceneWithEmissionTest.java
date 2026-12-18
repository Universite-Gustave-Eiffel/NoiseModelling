/**
 * NoiseModelling is a library capable of producing noise maps. It can be freely used either for research and education, as well as by experts in a professional use.
 * <p>
 * NoiseModelling is distributed under GPL 3 license. You can read a copy of this License in the file LICENCE provided with this software.
 * <p>
 * Official webpage : http://noise-planet.org/noisemodelling.html
 * Contact: contact@noise-planet.org
 */

package org.noise_planet.noisemodelling.jdbc;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.h2gis.api.EmptyProgressVisitor;
import org.h2gis.functions.factory.H2GISDBFactory;
import org.h2gis.utilities.GeometryTableUtilities;
import org.h2gis.utilities.JDBCUtilities;
import org.h2gis.utilities.TableLocation;
import org.h2gis.utilities.dbtypes.DBTypes;
import org.h2gis.utilities.dbtypes.DBUtils;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.*;
import org.locationtech.jts.io.ParseException;
import org.locationtech.jts.io.WKTReader;
import org.noise_planet.noisemodelling.jdbc.input.SceneDatabaseInputSettings;
import org.noise_planet.noisemodelling.jdbc.input.DefaultTableLoader;
import org.noise_planet.noisemodelling.jdbc.input.SceneWithEmission;
import org.noise_planet.noisemodelling.jdbc.output.AttenuationOutputMultiThread;
import org.noise_planet.noisemodelling.jdbc.output.NoiseMapWriter;
import org.noise_planet.noisemodelling.jdbc.utils.CellIndex;
import org.noise_planet.noisemodelling.pathfinder.PathFinder;
import org.noise_planet.noisemodelling.pathfinder.delaunay.LayerDelaunayError;
import org.noise_planet.noisemodelling.pathfinder.profilebuilder.CutProfile;
import org.noise_planet.noisemodelling.pathfinder.profilebuilder.ProfileBuilder;
import org.noise_planet.noisemodelling.pathfinder.profilebuilder.SurfaceAbsorption;
import org.noise_planet.noisemodelling.pathfinder.utils.AcousticIndicatorsFunctions;
import org.noise_planet.noisemodelling.propagation.*;
import org.noise_planet.noisemodelling.propagation.cnossos.CnossosAttenuationParameters;
import org.noise_planet.noisemodelling.propagation.cnossos.DiscreteFavourableProbability;
import org.noise_planet.noisemodelling.propagation.cnossos.FavourableProbability;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.noise_planet.noisemodelling.pathfinder.utils.AcousticIndicatorsFunctions.*;

/**
 * Test class evaluation and testing attenuation values.
 */
public class SceneWithEmissionTest {
    private static final Logger LOGGER = LoggerFactory.getLogger(SceneWithEmissionTest.class);
    private static final double HUMIDITY = 70;
    private static final double TEMPERATURE = 10;
    public boolean verbose = false;

    private List<Long> testIgnoreNonSignificantSourcesParam(Connection connection, double maxError) throws SQLException, IOException {
        return testIgnoreNonSignificantSourcesParam(connection, maxError, "BUILDINGS",
                "LW_ROADS", "RECEIVERS", "");
    }

    private List<Long> testIgnoreNonSignificantSourcesParam(
            Connection connection, double maxError, String buildingsTableName, String sourcesTableName,
            String receiverTableName, String sourcesEmissionTableName) throws SQLException, IOException {

        // Init NoiseModelling
        NoiseMapByReceiverMaker noiseMap = new NoiseMapByReceiverMaker(buildingsTableName,
                sourcesTableName, receiverTableName);

        noiseMap.setMaximumPropagationDistance(5000.0);
        noiseMap.setSoundReflectionOrder(1);
        noiseMap.setThreadCount(1);
        noiseMap.setComputeHorizontalDiffraction(true);
        noiseMap.setComputeVerticalDiffraction(true);
        if(!sourcesEmissionTableName.isEmpty()) {
            noiseMap.setSourcesEmissionTableName(sourcesEmissionTableName);
        }
        NoiseMapDatabaseParameters parameters = noiseMap.getNoiseMapDatabaseParameters();
        parameters.mergeSources = false;
        parameters.maximumError = maxError;

        // Building height field name
        noiseMap.setHeightField("HEIGHT");


        noiseMap.setSubDivideCell(false);

        noiseMap.run(connection, new EmptyProgressVisitor());

        Statement st = connection.createStatement();
        List<Long> sourcePks = new LinkedList<>();
        try(ResultSet rs = st.executeQuery("SELECT DISTINCT IDSOURCE FROM " + parameters.receiversLevelTable)) {
            while (rs.next()) {
                sourcePks.add(rs.getLong(1));
            }
        }
        return sourcePks;
    }

    static public void assertInferiorThan(double expected, double actual) {
        assertTrue(expected < actual, String.format(Locale.ROOT, "Expected %f < %f", expected, actual));
    }

    /**
     * Test optimisation feature {@link NoiseMapDatabaseParameters#setMaximumError(double)}
     * This feature is disabled and all sound sources are computed
     */
    @Test
    public void testIgnoreNonSignificantSources() throws Exception {
        final double maxError = 0.5;
        try (Connection connection =
                     JDBCUtilities.wrapConnection(
                             H2GISDBFactory.createSpatialDataBase(
                                     "testReceiverOverBuilding", true, ""))) {
            try (Statement st = connection.createStatement()) {
                st.execute(Utils.getRunScriptRes("scenario_skip_far_source.sql"));



                List<Long> allSourcesPk = testIgnoreNonSignificantSourcesParam(connection, 0.);
                List<Long> ignoreFarSourcesPk = testIgnoreNonSignificantSourcesParam(connection, maxError);
                assertEquals(2, allSourcesPk.size());
                assertEquals(1, ignoreFarSourcesPk.size());
            }
        }
    }

    private static Map<String, Double> fetchReceiverLevel(Connection connection) throws SQLException {
        Map<String, Double> allSourcesReceiverLevel = new HashMap<>();
        try (Statement st = connection.createStatement()) {
            try (ResultSet rs = st.executeQuery("SELECT PERIOD, LEQ FROM RECEIVERS_LEVEL")) {
                // Sum contribution of all sources
                while (rs.next()) {
                    allSourcesReceiverLevel.merge(rs.getString("PERIOD"), dBToW(rs.getDouble("LEQ")), Double::sum);
                }
            }
        }
        return allSourcesReceiverLevel;
    }

    private static double[] createFlatSpectrum(ProfileBuilder profileBuilder, double levelDb) {
        double[] spectrum = new double[profileBuilder.frequencyArray.size()];
        Arrays.fill(spectrum, AcousticIndicatorsFunctions.dBToW(levelDb));
        return spectrum;
    }

    private static CnossosAttenuationParameters createPeriodParameters(SceneWithEmission scene, FavourableProbability favourableProbability) {
        CnossosAttenuationParameters parameters = new CnossosAttenuationParameters((CnossosAttenuationParameters) scene.defaultParameters);
        parameters.setHumidity(HUMIDITY);
        parameters.setTemperature(TEMPERATURE);
        parameters.setWindRose(favourableProbability);
        return parameters;
    }

    private static AttenuationOutputMultiThread runSceneWithMaximumError(SceneWithEmission scene, double maxError) {
        AttenuationOutputMultiThread output = new AttenuationOutputMultiThread(scene);
        output.noiseMapDatabaseParameters.setMaximumError(maxError);
        output.noiseMapDatabaseParameters.setMergeSources(false);
        output.noiseMapDatabaseParameters.setExportRaysMethod(NoiseMapDatabaseParameters.ExportRaysMethods.TO_RAYS_TABLE);
        output.noiseMapDatabaseParameters.setExportAttenuationMatrix(true);
        PathFinder computeRays = new PathFinder(scene);
        computeRays.setThreadCount(1);
        computeRays.run(output);
        return output;
    }

    private static Map<String, Double> aggregateGlobalLevelsByPeriod(Collection<ReceiverNoiseLevel> receiverLevels) {
        Map<String, Double> levelsByPeriod = new HashMap<>();
        for (ReceiverNoiseLevel receiverNoiseLevel : receiverLevels) {
            levelsByPeriod.merge(receiverNoiseLevel.period,
                    sumArray(AcousticIndicatorsFunctions.dBToW(receiverNoiseLevel.levels)), Double::sum);
        }
        return levelsByPeriod;
    }

    private static Map<String, Integer> countSourcePeriodReceiverLevels(Collection<ReceiverNoiseLevel> receiverLevels) {
        Map<String, Integer> counts = new HashMap<>();
        for (ReceiverNoiseLevel receiverNoiseLevel : receiverLevels) {
            String key = receiverNoiseLevel.period + "#" + receiverNoiseLevel.source.sourcePk;
            counts.merge(key, 1, Integer::sum);
        }
        return counts;
    }

    private static Map<String, Integer> countSourcePeriodRays(Collection<AttenuationOutput> attenuationOutputs) {
        Map<String, Integer> counts = new HashMap<>();
        for (AttenuationOutput attenuationOutput : attenuationOutputs) {
            String key = attenuationOutput.getTimePeriod() + "#" + attenuationOutput.getCutProfile().getSource().sourcePk;
            counts.merge(key, 1, Integer::sum);
        }
        return counts;
    }

    private static void assertOutputsEquivalentWithinMaximumError(AttenuationOutputMultiThread baseline,
                                                                  AttenuationOutputMultiThread optimized,
                                                                  double maxError) {
        Map<String, Integer> baselineReceiverKeys = countSourcePeriodReceiverLevels(baseline.resultsCache.receiverLevels);
        Map<String, Integer> optimizedReceiverKeys = countSourcePeriodReceiverLevels(optimized.resultsCache.receiverLevels);
        assertEquals(baselineReceiverKeys, optimizedReceiverKeys,
                "Optimized run should keep the same source-period receiver contributions as baseline");

        Map<String, Integer> baselineRayKeys = countSourcePeriodRays(baseline.resultsCache.attenuationOutputs);
        Map<String, Integer> optimizedRayKeys = countSourcePeriodRays(optimized.resultsCache.attenuationOutputs);
        assertEquals(baselineRayKeys, optimizedRayKeys,
                "Optimized run should keep the same source-period ray contributions as baseline");

        Map<String, Double> baselineLevels = aggregateGlobalLevelsByPeriod(baseline.resultsCache.receiverLevels);
        Map<String, Double> optimizedLevels = aggregateGlobalLevelsByPeriod(optimized.resultsCache.receiverLevels);
        assertEquals(baselineLevels.keySet(), optimizedLevels.keySet(),
                "Optimized run should keep the same period coverage as baseline");
        for (Map.Entry<String, Double> entry : baselineLevels.entrySet()) {
            String period = entry.getKey();
            double baselineDb = wToDb(entry.getValue());
            double optimizedDb = wToDb(optimizedLevels.get(period));
            assertTrue(Math.abs(baselineDb - optimizedDb) <= maxError,
                    String.format(Locale.ROOT,
                            "Period %s differs by %.2f dB, expected <= %.2f dB", period,
                            Math.abs(baselineDb - optimizedDb), maxError));
        }
    }

    private static long runDynamicConfMaxErrorFixture(double maxError) throws Exception {
        String dbName = "dynamicConfMaxError_" + Long.toUnsignedString(Double.doubleToLongBits(maxError));
        try (Connection connection =
                     JDBCUtilities.wrapConnection(H2GISDBFactory.createSpatialDataBase(dbName, true, ""))) {
            try (Statement st = connection.createStatement()) {
                st.execute(String.format("CALL SHPREAD('%s', 'BUILDINGS')",
                        SceneWithEmissionTest.class.getResource("dynamicConfMaxErrorTest/buldings_test.shp").getFile()));
                st.execute(String.format("CALL SHPREAD('%s', 'SOURCES')",
                        SceneWithEmissionTest.class.getResource("dynamicConfMaxErrorTest/sources_test.shp").getFile()));
                st.execute(String.format("CALL SHPREAD('%s', 'RECEIVERS')",
                        SceneWithEmissionTest.class.getResource("dynamicConfMaxErrorTest/receivers_test.shp").getFile()));
            }

            splitDynamicSourcesPeriod(connection, "SOURCES", "PK", "PERIOD",
                    "SOURCES_GEOM", "SOURCES_EMISSION");

            NoiseMapByReceiverMaker noiseMap = new NoiseMapByReceiverMaker("BUILDINGS", "SOURCES_GEOM", "RECEIVERS");
            noiseMap.setSubDivideCell(false);
            noiseMap.setThreadCount(1);
            noiseMap.setHeightField("HEIGHT");
            noiseMap.setSourcesEmissionTableName("SOURCES_EMISSION");
            noiseMap.setMaximumPropagationDistance(100);
            noiseMap.setMaximumReflectionDistance(50);
            noiseMap.setSoundReflectionOrder(0);
            noiseMap.setComputeHorizontalDiffraction(true);
            noiseMap.setComputeVerticalDiffraction(true);
            noiseMap.getNoiseMapDatabaseParameters().setMergeSources(true);
            noiseMap.getNoiseMapDatabaseParameters().setMaximumError(maxError);
            noiseMap.getNoiseMapDatabaseParameters().setExportRaysMethod(NoiseMapDatabaseParameters.ExportRaysMethods.TO_RAYS_TABLE);
            noiseMap.getNoiseMapDatabaseParameters().setRaysTable("RAYS");
            noiseMap.getNoiseMapDatabaseParameters().setExportAttenuationMatrix(true);
            noiseMap.getNoiseMapDatabaseParameters().setExportAttenuationOutput(true);
            noiseMap.getNoiseMapDatabaseParameters().keepAbsorption = true;

            DefaultTableLoader defaultTableLoader = (DefaultTableLoader) noiseMap.getPropagationProcessDataFactory();
            // Set homogeneous propagation conditions
            CnossosAttenuationParameters parameters = (CnossosAttenuationParameters) defaultTableLoader.defaultParameters;
            parameters.setWindRose(new DiscreteFavourableProbability(new double[DiscreteFavourableProbability.DEFAULT_WIND_ROSE.length]));

            noiseMap.run(connection, new EmptyProgressVisitor());

            return JDBCUtilities.getRowCount(connection, noiseMap.getNoiseMapDatabaseParameters().getRaysTable());
        }
    }

    private static void splitDynamicSourcesPeriod(Connection connection, String tableSourceDynamic,
                                                  String sourceIndexFieldName, String sourcePeriodFieldName,
                                                  String sourceGeomTableName, String sourceEmissionTableName)
            throws SQLException {
        DBTypes dbType = DBUtils.getDBType(connection.unwrap(Connection.class));
        String sourceIndexField = TableLocation.capsIdentifier(sourceIndexFieldName, dbType);
        String sourcePeriodField = TableLocation.capsIdentifier(sourcePeriodFieldName, dbType);

        try (Statement st = connection.createStatement()) {
            st.execute("DROP TABLE IF EXISTS " + sourceGeomTableName);
            st.execute("DROP TABLE IF EXISTS " + sourceEmissionTableName);
        }

        List<String> columnNames = new ArrayList<>(JDBCUtilities.getColumnNames(connection, tableSourceDynamic));
        columnNames.remove(TableLocation.capsIdentifier("THE_GEOM", dbType));
        columnNames.remove(sourcePeriodField);
        columnNames.remove(sourceIndexField);
        String additionalColumns = String.join(", ", columnNames);
        int sridSources = GeometryTableUtilities.getSRID(connection, TableLocation.parse(tableSourceDynamic, dbType));

        try (Statement st = connection.createStatement()) {
            st.execute("CREATE TABLE " + sourceGeomTableName + "(IDSOURCE INT PRIMARY KEY, THE_GEOM GEOMETRY) " +
                    "AS SELECT " + sourceIndexField + " IDSOURCE, ANY_VALUE(THE_GEOM) THE_GEOM FROM " +
                    tableSourceDynamic + " GROUP BY IDSOURCE");
            st.execute("CREATE TABLE " + sourceEmissionTableName + " AS SELECT " + sourceIndexField + " IDSOURCE, " +
                    sourcePeriodField + " PERIOD, " + additionalColumns + " FROM " + tableSourceDynamic);
            st.execute("CREATE INDEX ON " + sourceEmissionTableName + " (IDSOURCE, PERIOD)");
            st.execute("SELECT UpdateGeometrySRID('" + sourceGeomTableName + "','the_geom', " + sridSources + ")");
        }
    }

    /**
     * Test optimisation feature {@link NoiseMapDatabaseParameters#setMaximumError(double)}
     * This feature is disabled and all sound sources are computed
     */
    @Test
    public void testIgnoreNonSignificantSources2() throws Exception {
        final double maxError = 3.0;

        try (Connection connection =
                     JDBCUtilities.wrapConnection(
                             H2GISDBFactory.createSpatialDataBase(
                                     "testIgnoreNonSignificantSources2", true, ""))) {
            try (Statement st = connection.createStatement()) {
                st.execute(Utils.getRunScriptRes("skip_far_source2.sql"));
                List<Long> allSourcesPk = testIgnoreNonSignificantSourcesParam(connection, 0.,
                        "BUILDINGS", "SOURCES_GEOM",
                        "RECEIVERS", "SOURCES_EMISSION");
                Map<String, Double> allSourcesReceiverLevel = fetchReceiverLevel(connection);
                List<Long> ignoreFarSourcesPk = testIgnoreNonSignificantSourcesParam(connection, maxError,
                        "BUILDINGS", "SOURCES_GEOM",
                        "RECEIVERS", "SOURCES_EMISSION");

                Map<String, Double> someSourcesReceiverLevel = fetchReceiverLevel(connection);
                // The noise level error should be in the expected range
                for (Map.Entry<String, Double> entry : allSourcesReceiverLevel.entrySet()) {
                    String period = entry.getKey();
                    double levelAllSources = wToDb(entry.getValue());
                    assertTrue(someSourcesReceiverLevel.containsKey(period));
                    double levelLimitedSources = wToDb(someSourcesReceiverLevel.get(period));
                    assertTrue(Math.abs(levelAllSources - levelLimitedSources) < maxError);
                }
                // Some sources should be skipped or maxDbError not doing its job
                assertNotEquals( allSourcesPk.size(), ignoreFarSourcesPk.size());
            }
        }
    }

    /**
     * Test optimisation feature {@link NoiseMapDatabaseParameters#setMaximumError(double)}
     * when sources do not emit in the same periods. Close sources emit only in period PA,
     * far sources only in period PB. The pruning must not stop looking for sources while
     * period PB still expects significant power from the far sources.
     */
    @Test
    public void testIgnoreNonSignificantSourcesDisjointPeriods() throws Exception {
        final double maxError = 0.5;
        try (Connection connection =
                     JDBCUtilities.wrapConnection(
                             H2GISDBFactory.createSpatialDataBase(
                                     "testDisjointPeriods", true, ""))) {
            try (Statement st = connection.createStatement()) {
                st.execute("CREATE TABLE BUILDINGS(THE_GEOM GEOMETRY, HEIGHT DOUBLE)");
                st.execute("CREATE TABLE SOURCES_GEOM(PK INT PRIMARY KEY, THE_GEOM GEOMETRY(POINTZ, 2154))");
                st.execute("CREATE TABLE SOURCES_EMISSION(PERIOD VARCHAR NOT NULL, IDSOURCE INT NOT NULL," +
                        " HZ63 REAL, HZ125 REAL, HZ250 REAL, HZ500 REAL," +
                        " HZ1000 REAL, HZ2000 REAL, HZ4000 REAL, HZ8000 REAL)");
                st.execute("CREATE TABLE RECEIVERS(PK INT PRIMARY KEY, THE_GEOM GEOMETRY(POINTZ, 2154))");
                st.execute("INSERT INTO RECEIVERS VALUES(1, ST_GeomFromText('POINT Z(700000 6600000 1.5)', 2154))");
                int sourceCount = 40;
                for (int i = 0; i < sourceCount; i++) {
                    double angle = 2 * Math.PI * i / sourceCount;
                    // ring of close sources, emitting only in period PA
                    st.execute(String.format(Locale.ROOT,
                            "INSERT INTO SOURCES_GEOM VALUES(%d, ST_GeomFromText('POINT Z(%.2f %.2f 0.5)', 2154))",
                            i, 700000 + 100 * Math.cos(angle), 6600000 + 100 * Math.sin(angle)));
                    st.execute("INSERT INTO SOURCES_EMISSION VALUES('PA', " + i +
                            ", 95, 95, 95, 95, 95, 95, 95, 95)");
                    // ring of far sources, emitting only in period PB
                    st.execute(String.format(Locale.ROOT,
                            "INSERT INTO SOURCES_GEOM VALUES(%d, ST_GeomFromText('POINT Z(%.2f %.2f 0.5)', 2154))",
                            sourceCount + i, 700000 + 600 * Math.cos(angle), 6600000 + 600 * Math.sin(angle)));
                    st.execute("INSERT INTO SOURCES_EMISSION VALUES('PB', " + (sourceCount + i) +
                            ", 95, 95, 95, 95, 95, 95, 95, 95)");
                }
            }

            testIgnoreNonSignificantSourcesParam(connection, 0., "BUILDINGS", "SOURCES_GEOM",
                    "RECEIVERS", "SOURCES_EMISSION");
            Map<String, Double> allSourcesReceiverLevel = fetchReceiverLevel(connection);
            testIgnoreNonSignificantSourcesParam(connection, maxError, "BUILDINGS", "SOURCES_GEOM",
                    "RECEIVERS", "SOURCES_EMISSION");
            Map<String, Double> someSourcesReceiverLevel = fetchReceiverLevel(connection);

            // The remaining power budget of the pruning is an estimate, so the level error
            // can be a little over maxError. Twice maxError still catches a period cut too early.
            for (Map.Entry<String, Double> entry : allSourcesReceiverLevel.entrySet()) {
                String period = entry.getKey();
                double levelAllSources = wToDb(entry.getValue());
                assertTrue(someSourcesReceiverLevel.containsKey(period),
                        "No level found for period " + period);
                double levelLimitedSources = wToDb(someSourcesReceiverLevel.get(period));
                assertEquals(levelAllSources, levelLimitedSources, maxError * 2,
                        "Wrong level for period " + period);
            }
        }
    }

    /**
     * Check if Li coefficient computation and line source subdivision are correctly done
     */
    @Test
    public void testSourceLines()  throws ParseException {

        // First Compute the scene with only point sources at 1m each
        GeometryFactory factory = new GeometryFactory();
        WKTReader wktReader = new WKTReader(factory);
        LineString geomSource = (LineString)wktReader.read("LINESTRING (51 40.5 0.05, 51 55.5 0.05)");

        //Create obstruction test object
        ProfileBuilder builder = new ProfileBuilder();

        builder.addGroundEffect(factory.toGeometry(new Envelope(0, 50, -250, 250)), 0.9);
        builder.addGroundEffect(factory.toGeometry(new Envelope(50, 150, -250, 250)), 0.5);
        builder.addGroundEffect(factory.toGeometry(new Envelope(150, 225, -250, 250)), 0.2);

        builder.finishFeeding();

        double[] roadLvl = AcousticIndicatorsFunctions.dBToW(new double[]{25.65, 38.15, 54.35, 60.35, 74.65, 66.75, 59.25, 53.95});

        SceneWithEmission scene = new SceneWithEmission(builder);
        scene.addReceiver(scene.profileBuilder.offsetCoordinatesToAltitudeUsingDigitalElevationModel(
                new Coordinate[]{new Coordinate(50, 50, 0.05), new Coordinate(48, 50, 4), new Coordinate(44, 50, 4),
                        new Coordinate(40, 50, 4), new Coordinate(20, 50, 4), new Coordinate(0, 50, 4)}, false));

        List<Coordinate> srcPtsRef = new ArrayList<>();
        PathFinder.splitLineStringIntoPoints(geomSource, 1.0, srcPtsRef);
        for (long i = 0; i < srcPtsRef.size(); i++) {
            Coordinate srcPtRef = srcPtsRef.get((int) i);
            scene.addSource(i, scene.profileBuilder.makeGeometryRelativeZToAbsolute(factory.createPoint(srcPtRef), false));
            scene.addSourceEmission(i, "", roadLvl);
        }

        scene.setComputeHorizontalDiffraction(true);
        scene.setComputeVerticalDiffraction(true);
        scene.maxSrcDist = 2000;

        AttenuationParameters attData = scene.defaultParameters;
        attData.setHumidity(70);
        attData.setTemperature(10);

        AttenuationOutputMultiThread propDataOut = new AttenuationOutputMultiThread(scene);

        PathFinder computeRays = new PathFinder(scene);
        computeRays.setThreadCount(1);
        computeRays.run(propDataOut);


        // Second compute the same scene but with a line source
        scene.clearSources();
        scene.addSource(1L, geomSource);
        scene.addSourceEmission(1L, "", roadLvl);

        AttenuationOutputMultiThread propDataOutTest = new AttenuationOutputMultiThread(scene);
        computeRays.run(propDataOutTest);

        List<ReceiverNoiseLevel> levelsPerReceiver = new ArrayList<>(propDataOut.resultsCache.receiverLevels);
        List<ReceiverNoiseLevel> levelsPerReceiverLines = new ArrayList<>(propDataOutTest.resultsCache.receiverLevels);

        assertEquals(6, levelsPerReceiver.size());
        assertEquals(6, levelsPerReceiverLines.size());

        for(int i = 0; i < levelsPerReceiver.size(); i++) {
            assertArrayEquals(levelsPerReceiver.get(i).levels, levelsPerReceiverLines.get(i).levels, 0.2);
        }
    }



    /**
     * Test of convergence of power at receiver when increasing the reflection order
     * Event at 100 order of reflection then final noise level should not be
     * superior to 3.0 decibels compared to direct power
     */
    @Test
    public void testReflexionConvergence() {

        //Profile building
        List<Integer> alphaWallFrequencies = Arrays.asList(AcousticIndicatorsFunctions.asOctaveBands(
               ProfileBuilder.DEFAULT_FREQUENCIES_THIRD_OCTAVE));
        List<Double> alphaWall = new ArrayList<>(alphaWallFrequencies.size());
        for(int frequency : alphaWallFrequencies) {
            alphaWall.add(SurfaceAbsorption.getWallAlpha(100000, frequency));
        }

        ProfileBuilder profileBuilder = new ProfileBuilder()
                .addWall(new Coordinate[]{
                        new Coordinate(6, 0, 4),
                        new Coordinate(-5, 12, 4),
                }, alphaWall, 0)
                .addWall(new Coordinate[]{
                        new Coordinate(14, 4, 4),
                        new Coordinate(3, 16, 4),
                }, alphaWall, 1);
        profileBuilder.finishFeeding();


        double[] sourcePower = new double[profileBuilder.frequencyArray.size()];
        Arrays.fill(sourcePower,  AcousticIndicatorsFunctions.dBToW(70.0));

        //Propagation data building
        SceneWithEmission scene = new SceneWithEmission(profileBuilder);
        GeometryFactory f = new GeometryFactory();
        scene.addSource(1L, f.createPoint(new Coordinate(8, 5.5, 0.1)));
        scene.addReceiver(new Coordinate(4.5, 8, 1.6));
        scene.setDefaultGroundAttenuation(0.5);
        scene.addSourceEmission(1L, "", sourcePower);

        scene.maxSrcDist = 100*800;
        scene.maxRefDist = 100*800;
        //Propagation process path data building
        AttenuationParameters attData = new AttenuationParameters();
        attData.setHumidity(HUMIDITY);
        attData.setTemperature(TEMPERATURE);

        double firstPowerAtReceiver = 0;
        for(int i = 0; i < 100; i++) {

            //Out and computation settings
            AttenuationOutputMultiThread propDataOut = new AttenuationOutputMultiThread(scene);
            scene.reflexionOrder = i;
            PathFinder computeRays = new PathFinder(scene);
            computeRays.setThreadCount(1);

            //Run computation
            computeRays.run(propDataOut);

            //Actual values
            // number of propagation rays between two walls = reflectionOrder * 4 + 2
            // number of cutProfile between two walls = reflectionOrder * 2 + 1
            assertEquals(i * 2 + 1, propDataOut.resultsCache.cutProfileCount.get());

            double globalPowerAtReceiver = AcousticIndicatorsFunctions.sumDbArray(propDataOut.resultsCache.receiverLevels.pop().levels);
            if(i == 0) {
                firstPowerAtReceiver = globalPowerAtReceiver;
            } else {
                assertEquals(firstPowerAtReceiver, globalPowerAtReceiver, 3.0);
            }
        }
    }


    /**
     * Test reported issue with receiver over building
     */
    @Test
    public void testReceiverOverBuilding() throws LayerDelaunayError, ParseException {

        GeometryFactory factory = new GeometryFactory();
        //Scene dimension
        Envelope cellEnvelope = new Envelope(new Coordinate(-1200, -1200, 0.), new Coordinate(1200, 1200, 0.));

        WKTReader wktReader = new WKTReader();
        //Create obstruction test object
        ProfileBuilder builder = new ProfileBuilder();

        builder.addGroundEffect(factory.toGeometry(new Envelope(0, 50, -250, 250)), 0.9);
        builder.addGroundEffect(factory.toGeometry(new Envelope(50, 150, -250, 250)), 0.5);
        builder.addGroundEffect(factory.toGeometry(new Envelope(150, 225, -250, 250)), 0.2);

        builder.addBuilding(wktReader.read("POLYGON ((-111 -35 10, -111 82 10, 70 82 10, 70 285 10, 282 285 10, 282 -35 10, -111 -35 10))"), -1);

        builder.finishFeeding();

        double[] roadLvl = AcousticIndicatorsFunctions.dBToW(new double[]{25.65, 38.15, 54.35, 60.35, 74.65, 66.75, 59.25, 53.95});

        SceneWithEmission scene = new SceneWithEmission(builder);
        scene.addReceiver(new Coordinate(162, 80, 150));
        scene.addSource(1L, factory.createPoint(new Coordinate(-150, 200, 1)));
        scene.setComputeHorizontalDiffraction(true);
        scene.setComputeVerticalDiffraction(true);
        scene.addSourceEmission(1L, "", roadLvl);

        scene.maxSrcDist = 2000;

        scene.defaultParameters.setHumidity(70);
        scene.defaultParameters.setTemperature(10);

        PathFinder computeRays = new PathFinder(scene);
        computeRays.setThreadCount(1);
        AttenuationOutputMultiThread outputMultiThread = new AttenuationOutputMultiThread(scene);
        computeRays.run(outputMultiThread);

        assertEquals(1, outputMultiThread.resultsCache.queueSize.get());

        assertEquals(14.6, AcousticIndicatorsFunctions.wToDb(sumArray(roadLvl.length,
                AcousticIndicatorsFunctions.dBToW(outputMultiThread.resultsCache.receiverLevels.pop().levels))),
                0.1);
    }

    @Test
    public void testMaximumErrorMultiPeriodOverlappingSourcesFreeField() {
        final double maxError = 0.1;
        GeometryFactory factory = new GeometryFactory();

        ProfileBuilder builder = new ProfileBuilder();
        builder.finishFeeding();

        SceneWithEmission scene = new SceneWithEmission(builder);
        scene.addReceiver(new Coordinate(0, 0, 4.0));
        scene.setComputeHorizontalDiffraction(false);
        scene.setComputeVerticalDiffraction(false);
        scene.setReflexionOrder(0);
        scene.maxSrcDist = 500;
        scene.defaultParameters.setHumidity(HUMIDITY);
        scene.defaultParameters.setTemperature(TEMPERATURE);
        scene.attenuationParametersPerPeriod.put("T0", createPeriodParameters(scene, new DiscreteFavourableProbability()));
        scene.attenuationParametersPerPeriod.put("T1", createPeriodParameters(scene, new DiscreteFavourableProbability(0)));

        scene.addSource(1L, factory.createPoint(new Coordinate(5, 0, 0.05)));
        scene.addSourceEmission(1L, "T0", createFlatSpectrum(builder, 120.0));

        Coordinate duplicatedSource = new Coordinate(60, 0, 0.05);
        scene.addSource(2L, factory.createPoint(duplicatedSource));
        scene.addSourceEmission(2L, "T1", createFlatSpectrum(builder, 112.0));
        scene.addSource(3L, factory.createPoint(new Coordinate(duplicatedSource)));
        scene.addSourceEmission(3L, "T1", createFlatSpectrum(builder, 112.0));

        AttenuationOutputMultiThread baseline = runSceneWithMaximumError(scene, 0.0);
        AttenuationOutputMultiThread optimized = runSceneWithMaximumError(scene, maxError);

        assertOutputsEquivalentWithinMaximumError(baseline, optimized, maxError);
    }

    @Test
    public void testMaximumErrorMultiPeriodOverlappingSourcesWithReflection() {
        final double maxError = 0.1;
        GeometryFactory factory = new GeometryFactory();

        List<Integer> alphaWallFrequencies = Arrays.asList(AcousticIndicatorsFunctions.asOctaveBands(
                ProfileBuilder.DEFAULT_FREQUENCIES_THIRD_OCTAVE));
        List<Double> alphaWall = new ArrayList<>(alphaWallFrequencies.size());
        for(int frequency : alphaWallFrequencies) {
            alphaWall.add(SurfaceAbsorption.getWallAlpha(100000, frequency));
        }

        ProfileBuilder profileBuilder = new ProfileBuilder()
                .addWall(new Coordinate[]{
                        new Coordinate(6, 0, 4),
                        new Coordinate(-5, 12, 4),
                }, alphaWall, 0)
                .addWall(new Coordinate[]{
                        new Coordinate(14, 4, 4),
                        new Coordinate(3, 16, 4),
                }, alphaWall, 1);
        profileBuilder.finishFeeding();

        SceneWithEmission scene = new SceneWithEmission(profileBuilder);
        scene.addReceiver(new Coordinate(4.5, 8, 1.6));
        scene.setDefaultGroundAttenuation(0.5);
        scene.setComputeHorizontalDiffraction(false);
        scene.setComputeVerticalDiffraction(false);
        scene.setReflexionOrder(1);
        scene.maxSrcDist = 500;
        scene.maxRefDist = 500;
        scene.defaultParameters.setHumidity(HUMIDITY);
        scene.defaultParameters.setTemperature(TEMPERATURE);
        scene.attenuationParametersPerPeriod.put("T0", createPeriodParameters(scene, new DiscreteFavourableProbability()));
        scene.attenuationParametersPerPeriod.put("T1", createPeriodParameters(scene, new DiscreteFavourableProbability(0)));

        scene.addSource(1L, factory.createPoint(new Coordinate(2.5, 8, 0.1)));
        scene.addSourceEmission(1L, "T0", createFlatSpectrum(profileBuilder, 120.0));

        Coordinate duplicatedSource = new Coordinate(8, 5.5, 0.1);
        scene.addSource(2L, factory.createPoint(duplicatedSource));
        scene.addSourceEmission(2L, "T1", createFlatSpectrum(profileBuilder, 112.0));
        scene.addSource(3L, factory.createPoint(new Coordinate(duplicatedSource)));
        scene.addSourceEmission(3L, "T1", createFlatSpectrum(profileBuilder, 112.0));

        AttenuationOutputMultiThread baseline = runSceneWithMaximumError(scene, 0.0);
        assertTrue(baseline.resultsCache.attenuationOutputs.stream().anyMatch(attenuationOutput ->
                        attenuationOutput.getCutProfile().getProfileType() == CutProfile.PROFILE_TYPE.REFLECTION),
                "Baseline scene should include at least one reflection path");

        AttenuationOutputMultiThread optimized = runSceneWithMaximumError(scene, maxError);

        assertOutputsEquivalentWithinMaximumError(baseline, optimized, maxError);
    }

    @Test
    public void testReceiverReflectionIgnoreFilterInSingleThreadOutput() {
        GeometryFactory factory = new GeometryFactory();
        ProfileBuilder profileBuilder = new ProfileBuilder();
        profileBuilder
                .addBuilding(new Coordinate[]{
                        new Coordinate(0.0, -2.5, 5.0),
                        new Coordinate(1.0, -2.5, 5.0),
                        new Coordinate(1.0, 2.5, 5.0),
                        new Coordinate(0.0, 2.5, 5.0)
                })
                .finishFeeding();

        SceneWithEmission scene = new SceneWithEmission(profileBuilder);
        scene.addSource(1L, factory.createPoint(new Coordinate(11.49, 0.0, 2.0)));
        scene.addReceiver(1L, new Coordinate(1.49, 0.0, 2.0), 0.5);
        scene.addReceiver(2L, new Coordinate(1.49, 1.0, 2.0), 0.0);
        scene.defaultGroundAttenuation = 0.0;
        scene.reflexionOrder = 1;
        scene.maxSrcDist = 50.0;
        scene.setComputeHorizontalDiffraction(false);
        scene.setComputeVerticalDiffraction(false);
        scene.defaultParameters.setHumidity(HUMIDITY);
        scene.defaultParameters.setTemperature(TEMPERATURE);

        AttenuationOutputMultiThread output = new AttenuationOutputMultiThread(scene);
        output.noiseMapDatabaseParameters.setExportRaysMethod(
                NoiseMapDatabaseParameters.ExportRaysMethods.TO_RAYS_TABLE);
        output.noiseMapDatabaseParameters.setExportAttenuationMatrix(true);
        PathFinder computeRays = new PathFinder(scene);
        computeRays.setThreadCount(1);
        computeRays.run(output);

        Set<Long> receiversWithReflection = new HashSet<>();
        Set<Long> receiversWithDirectPath = new HashSet<>();
        for (AttenuationOutput attenuationOutput : output.resultsCache.attenuationOutputs) {
            long receiverPk = attenuationOutput.getCutProfile().getReceiver().receiverPk;
            if (attenuationOutput.getCutProfile().getProfileType() == CutProfile.PROFILE_TYPE.REFLECTION) {
                receiversWithReflection.add(receiverPk);
            } else if (attenuationOutput.getCutProfile().getProfileType() == CutProfile.PROFILE_TYPE.DIRECT) {
                receiversWithDirectPath.add(receiverPk);
            }
        }
        assertFalse(receiversWithReflection.contains(1L),
                "The JDBC single-thread output should ignore the reflection path for receiver 1.");
        assertTrue(receiversWithReflection.contains(2L),
                "The JDBC single-thread output should keep the reflection path for receiver 2.");
        assertEquals(Set.of(1L, 2L), receiversWithDirectPath,
                "Direct paths should be kept for both receivers.");
    }

    @Test
    public void testDynamicConfMaxErrorFixtureKeepsSameRayCount() throws Exception {
        long rayCountWithoutPruning = runDynamicConfMaxErrorFixture(0.0);
        long rayCountWithPruning = runDynamicConfMaxErrorFixture(0.1);

        assertTrue(rayCountWithoutPruning > 0, "Fixture should generate at least one ray");
        assertEquals(rayCountWithoutPruning, rayCountWithPruning,
                String.format(Locale.ROOT,
                        "Expected the same number of rays with confMaxError=0.0 and 0.1, but got %d and %d",
                        rayCountWithoutPruning, rayCountWithPruning));
    }

    /**
     * Comparison: line source (500 m) and 0.1 dB error simplification vs discretized point sources (1 m spacing) without error.
     * Free-field, no buildings, no ground effects (fully reflective), flat spectrum.
     * The difference at each receiver should be less than the maximum error parameter per frequency band.
     */
    @Test
    public void testLongLineSourceVsDiscretePointsMaximumError() throws ParseException {
        double maxError = 0.1;
        GeometryFactory factory = new GeometryFactory();

        // 500 m horizontal line source at height 0.05 m
        double cx = 250.0;
        double cy = 0.0;
        double halfLen = 250.0;
        double x1 = cx - halfLen;
        double x2 = cx + halfLen;

        WKTReader wktReader = new WKTReader(factory);
        LineString lineSource = (LineString) wktReader.read(
                "LINESTRING (" + x1 + " " + cy + " 0.05, " + x2 + " " + cy + " 0.05)");

        // Free-field: no buildings, no ground effect
        ProfileBuilder builder = new ProfileBuilder();
        builder.finishFeeding();

        double lwOctDb = 73.037;
        double[] roadLvl = new double[8];
        for (int i = 0; i < 8; i++) {
            roadLvl[i] = AcousticIndicatorsFunctions.dBToW(lwOctDb);
        }

        // Receivers at various distances and angles from mid-point of the line
        // Angles relative to the line direction: 0° = along line, 45° = diagonal, 90° = perpendicular
        double[] receiverDistances = {10, 50, 100, 200, 400};
        double[] receiverAngles = {0, 45, 90}; // degrees

        // === RUN 1: Discretized point sources at 1 m spacing ===
        SceneWithEmission scene = new SceneWithEmission(builder);
        List<String> receiverLabels = new ArrayList<>();
        for (double angleDeg : receiverAngles) {
            double angleRad = Math.toRadians(angleDeg);
            for (double dist : receiverDistances) {
                double rx = cx + dist * Math.cos(angleRad);
                double ry = cy + dist * Math.sin(angleRad);
                scene.addReceiver(new Coordinate(rx, ry, 4.0));
                receiverLabels.add(String.format("d=%dm, angle=%d°", (int) dist, (int) angleDeg));
            }
        }

        List<Coordinate> srcPts = new ArrayList<>();
        PathFinder.splitLineStringIntoPoints(lineSource, 1.0, srcPts);
        for (int i = 0; i < srcPts.size(); i++) {
            scene.addSource((long) i, factory.createPoint(srcPts.get(i)));
            scene.addSourceEmission((long) i, "", roadLvl);
        }

        scene.setComputeHorizontalDiffraction(false);
        scene.setComputeVerticalDiffraction(false);
        scene.setReflexionOrder(0);
        scene.maxSrcDist = 800;

        scene.defaultParameters.setHumidity(70);
        scene.defaultParameters.setTemperature(15);

        AttenuationOutputMultiThread outPoints = new AttenuationOutputMultiThread(scene);
        outPoints.noiseMapDatabaseParameters.setMaximumError(0);
        PathFinder computeRays = new PathFinder(scene);
        computeRays.setThreadCount(1);
        computeRays.run(outPoints);

        // === RUN 2: Single line source ===
        scene.clearSources();
        scene.addSource(1L, lineSource);
        scene.addSourceEmission(1L, "", roadLvl);
        AttenuationOutputMultiThread outLine = new AttenuationOutputMultiThread(scene);
        outLine.noiseMapDatabaseParameters.setMaximumError(maxError);
        computeRays.run(outLine);

        // === Compare results ===
        List<ReceiverNoiseLevel> pointLevels = new ArrayList<>(outPoints.resultsCache.receiverLevels);
        List<ReceiverNoiseLevel> lineLevels = new ArrayList<>(outLine.resultsCache.receiverLevels);

        int expectedCount = receiverDistances.length * receiverAngles.length;
        assertEquals(expectedCount, pointLevels.size(),
                "Expected one result per receiver (points)");
        assertEquals(expectedCount, lineLevels.size(),
                "Expected one result per receiver (line)");

        for (int i = 0; i < pointLevels.size(); i++) {
            double globalPoints = AcousticIndicatorsFunctions.sumDbArray(pointLevels.get(i).levels);
            double globalLine   = AcousticIndicatorsFunctions.sumDbArray(lineLevels.get(i).levels);
            double diff = Math.abs(globalPoints - globalLine);
            if(verbose) {
                LOGGER.info("Receiver {} ({}): points={} dB, line={} dB, diff={} dB", i, receiverLabels.get(i),
                        String.format("%.2f", globalPoints), String.format("%.2f", globalLine), String.format("%.2f",
                                diff));
            }
            assertTrue(diff < maxError,
                    "Difference between line and point sources at receiver " + i +
                            " (" + receiverLabels.get(i) + ") is " + String.format("%.2f dB, expected < %.2f dB", diff, maxError));
        }
    }

    /**
     * Test if HZ fields in Source geometry table is recognized (no time periods)
     * @throws Exception if the connection to the database fails
     */
    @Test
    public void testSceneInputStructureGuessLwInGeometryTable() throws Exception {
        try(Connection connection = JDBCUtilities.wrapConnection(H2GISDBFactory.createSpatialDataBase(
                "testSceneInputStructureGuessLwInGeometryTable", true, ""))) {
            // Insert dummy data
            connection.createStatement().execute(Utils.getRunScriptRes("testGeometryWithLWFields.sql"));
            NoiseMapByReceiverMaker maker = new NoiseMapByReceiverMaker("BUILDINGS", "SOURCES", "RECEIVERS");
            maker.setSubDivideCell(false);
            maker.initialize(connection);
            assertEquals(SceneDatabaseInputSettings.INPUT_MODE.INPUT_MODE_LW, maker.getSceneInputSettings().getInputMode(),
                    "Scene input structure should be correctly identified as having LW in geometry table");
            SceneWithEmission sceneWithEmission = maker.getTableLoader().create(connection, new CellIndex(0, 0), new HashSet<>());
            assertEquals(1, sceneWithEmission.sourceGeometries.size());
            assertTrue(sceneWithEmission.wjSources.containsKey(1L), "Source with PK=1 should be present in wjSources");
            assertEquals(24, sceneWithEmission.wjSources.get(1L).getFirst().emission.length);
            assertEquals(dBToW(100.0), sceneWithEmission.wjSources.get(1L).getFirst().emission[0], 1e-6,
                    "First frequency band should have correct LW value converted to W");
        }
    }

    private static CutProfile loadCutProfile(Reader reader) throws IOException {
        ObjectMapper mapper = new ObjectMapper();
        return mapper.readValue(reader, CutProfile.class);
    }

    /**
     * Regression test, check if all rays are well exported in the rays table
     * @throws Exception if the connection to the database fails
     */
    @Test
    public void testExportRaysReflections() throws Exception {
            try (Connection connection =
                         JDBCUtilities.wrapConnection(H2GISDBFactory.createSpatialDataBase("testExportRaysReflections", true, ""))) {
                try (Statement st = connection.createStatement()) {
                    st.execute(String.format("CALL SHPREAD('%s', 'BUILDINGS')",
                            SceneWithEmissionTest.class.getResource("dynamicConfMaxErrorTest/buldings_test.shp").getFile()));
                    st.execute(String.format("CALL SHPREAD('%s', 'SOURCES')",
                            SceneWithEmissionTest.class.getResource("dynamicConfMaxErrorTest/sources_test.shp").getFile()));
                    st.execute("CREATE TABLE RECEIVERS(PK SERIAL PRIMARY KEY, THE_GEOM GEOMETRY(POINTZ, 2154)) AS SELECT 1 pk, ST_GeomFromText('POINTZ(673246.410 6579258.839 4)', 2154) the_geom");
                    splitDynamicSourcesPeriod(connection, "SOURCES", "PK", "PERIOD",
                            "SOURCES_GEOM", "SOURCES_EMISSION");
                    st.execute("UPDATE SOURCES_GEOM SET THE_GEOM = ST_UpdateZ(THE_GEOM, 0.05)");
                }

                NoiseMapByReceiverMaker noiseMap = new NoiseMapByReceiverMaker("BUILDINGS", "SOURCES_GEOM", "RECEIVERS");
                noiseMap.setSubDivideCell(false);
                noiseMap.setThreadCount(1);
                noiseMap.setHeightField("HEIGHT");
                noiseMap.setSourcesEmissionTableName("SOURCES_EMISSION");
                noiseMap.setMaximumPropagationDistance(100);
                noiseMap.setMaximumReflectionDistance(50);
                noiseMap.setSoundReflectionOrder(1);
                noiseMap.setComputeHorizontalDiffraction(false);
                noiseMap.setComputeVerticalDiffraction(false);
                noiseMap.getNoiseMapDatabaseParameters().setMaximumError(0.0);
                noiseMap.getNoiseMapDatabaseParameters().setExportRaysMethod(NoiseMapDatabaseParameters.ExportRaysMethods.TO_RAYS_TABLE);
                noiseMap.getNoiseMapDatabaseParameters().setRaysTable("RAYS");
                noiseMap.getNoiseMapDatabaseParameters().setExportAttenuationMatrix(true);
                noiseMap.getNoiseMapDatabaseParameters().setExportAttenuationOutput(true);
                noiseMap.getNoiseMapDatabaseParameters().keepAbsorption = true;

                DefaultTableLoader defaultTableLoader = (DefaultTableLoader) noiseMap.getPropagationProcessDataFactory();
                // Set homogeneous propagation conditions
                CnossosAttenuationParameters parameters = (CnossosAttenuationParameters) defaultTableLoader.defaultParameters;
                parameters.setWindRose(new DiscreteFavourableProbability(new double[DiscreteFavourableProbability.DEFAULT_WIND_ROSE.length]));

                noiseMap.run(connection, new EmptyProgressVisitor());

                assertTrue(JDBCUtilities.tableExists(connection, "RAYS"));

                Set<Integer> sourceIds = new HashSet<>();
                Set<String> profileTypes = new HashSet<>();
                Set<String> periods = new HashSet<>();
                try(Statement st = connection.createStatement();
                        ResultSet rs = st.executeQuery("SELECT IDSOURCE, PATH FROM RAYS")) {
                    while (rs.next()) {
                        sourceIds.add(rs.getInt("IDSOURCE"));
                        String jsonPath = rs.getString("PATH");
                        AttenuationOutput attenuationOutput = NoiseMapWriter.jsonToAttenuationOutput(jsonPath);
                        CutProfile.PROFILE_TYPE profileType = attenuationOutput.cutProfile.profileType;
                        profileTypes.add(profileType.name());
                        periods.add(attenuationOutput.getTimePeriod());
                    }
                }
                assertTrue(sourceIds.contains(1));
                assertTrue(sourceIds.contains(2));
                assertTrue(sourceIds.contains(3));
                assertTrue(profileTypes.contains(CutProfile.PROFILE_TYPE.DIRECT.name()));
                assertTrue(profileTypes.contains(CutProfile.PROFILE_TYPE.REFLECTION.name()));
                assertTrue(periods.contains("42"));
                assertTrue(periods.contains("43"));
                assertTrue(periods.contains("44"));

            }
    }
}

