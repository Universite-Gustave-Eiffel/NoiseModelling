/**
 * NoiseModelling is an open-source tool designed to produce environmental noise maps on very large urban areas. It can be used as a Java library or be controlled through a user friendly web interface.
 *
 * This version is developed by the DECIDE team from the Lab-STICC (CNRS) and by the Mixt Research Unit in Environmental Acoustics (Université Gustave Eiffel).
 * <http://noise-planet.org/noisemodelling.html>
 *
 * NoiseModelling is distributed under GPL 3 license. You can read a copy of this License in the file LICENCE provided with this software.
 *
 * Contact: contact@noise-planet.org
 *
 */

package org.noise_planet.noisemodelling.scripts

import groovy.sql.Sql
import org.h2.value.ValueBoolean
import org.h2gis.functions.io.shp.SHPRead
import org.h2gis.utilities.JDBCUtilities
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.noise_planet.noisemodelling.jdbc.NoiseMapByReceiverMaker
import org.noise_planet.noisemodelling.jdbc.NoiseMapDatabaseParameters
import org.noise_planet.noisemodelling.jdbc.input.DefaultTableLoader
import org.noise_planet.noisemodelling.propagation.DutchFavourableProbabilityFactory
import org.noise_planet.noisemodelling.scripts.Geometric_Tools.Set_Height
import org.noise_planet.noisemodelling.scripts.Import_and_Export.Import_File
import org.noise_planet.noisemodelling.scripts.NoiseModelling.*
import org.slf4j.Logger
import org.slf4j.LoggerFactory

import java.sql.SQLException

import static org.junit.jupiter.api.Assertions.*
/**
 * Test parsing of zip file using H2GIS database
 */
class TestNoiseModelling extends JdbcTestCase {
    Logger LOGGER = LoggerFactory.getLogger(TestNoiseModelling.class)


    @Test
    void testRoadEmissionFromDEN() {

        new Import_File().exec(connection,
                ["pathFile" : TestNoiseModelling.getResource("ROADS2.shp").getPath()])

        String res = new Road_Emission_from_Traffic().exec(connection,
                ["tableRoads": "ROADS2"]).result

        assertEquals("LW_ROADS", res)

        def fieldNames = JDBCUtilities.getColumnNames(connection, "LW_ROADS")

        def expectedOctaveFields = ["PK","THE_GEOM","HZD63","HZD125","HZD250","HZD500","HZD1000","HZD2000","HZD4000","HZD8000",
                "HZE63","HZE125","HZE250","HZE500","HZE1000","HZE2000","HZE4000","HZE8000",
                "HZN63","HZN125","HZN250","HZN500","HZN1000","HZN2000","HZN4000","HZN8000"]

        assertArrayEquals(expectedOctaveFields.toArray(new String[expectedOctaveFields.size()]), fieldNames.toArray(new String[fieldNames.size()]))

    }

    @Test
    void testRailWayEmissionFromDEN(@TempDir File temp) {

        def sql = new Sql(connection)

        sql.execute("DROP TABLE IF EXISTS LW_RAILWAY")


        new Import_File().exec(connection,
                ["pathFile" : TestNoiseModelling.getResource("Train/RAIL_SECTIONS.shp").getPath(),
                 "inputSRID": "2154"])

        new Import_File().exec(connection,
                ["pathFile" : TestNoiseModelling.getResource("Train/RAIL_TRAFFIC.dbf").getPath(),
                 "inputSRID": "2154"])

        new Import_File().exec(connection,
                ["pathFile" : TestNoiseModelling.getResource("Train/receivers_Railway_.shp").getPath(),
                 "inputSRID": "2154",
                 "tableName" : "RECEIVERS"])

        new Railway_Emission_from_Traffic().exec(connection,
                ["tableRailwayTraffic": "RAIL_TRAFFIC",
                 "tableRailwayTrack": "RAIL_SECTIONS"
                ])

        def fieldNames = JDBCUtilities.getColumnNames(connection, "LW_RAILWAY")

        def expected = ["PK_SECTION","THE_GEOM","DIR_ID","GS","HRAIL","CREF","HZD50","HZD63","HZD80","HZD100","HZD125",
                        "HZD160","HZD200","HZD250","HZD315","HZD400","HZD500","HZD630","HZD800","HZD1000","HZD1250",
                        "HZD1600","HZD2000","HZD2500","HZD3150","HZD4000","HZD5000","HZD6300","HZD8000","HZD10000",
                        "HZE50","HZE63","HZE80","HZE100","HZE125","HZE160","HZE200","HZE250","HZE315","HZE400",
                        "HZE500","HZE630","HZE800","HZE1000","HZE1250","HZE1600","HZE2000","HZE2500","HZE3150",
                        "HZE4000","HZE5000","HZE6300","HZE8000","HZE10000","HZN50","HZN63","HZN80","HZN100","HZN125",
                        "HZN160","HZN200","HZN250","HZN315","HZN400","HZN500","HZN630","HZN800","HZN1000","HZN1250",
                        "HZN1600","HZN2000","HZN2500","HZN3150","HZN4000","HZN5000","HZN6300","HZN8000","HZN10000","PK"]

        assertArrayEquals(expected.toArray(new String[expected.size()]), fieldNames.toArray(new String[fieldNames.size()]))


        SHPRead.importTable(connection, TestDatabaseManager.getResource("Train/buildings2.shp").getPath(),
                "BUILDINGS", ValueBoolean.TRUE)

        sql.execute("DROP TABLE IF EXISTS LDAY_GEOM")

        new Noise_level_from_source().exec(connection,
                ["tableBuilding" : "BUILDINGS",
                 "tableSources"  : "LW_RAILWAY",
                 "tableReceivers": "RECEIVERS",
                 "confMaxSrcDist": 500,
                 "confMaxError"  : 5.0])

        assertTrue(JDBCUtilities.tableExists(connection, NoiseMapDatabaseParameters.DEFAULT_RECEIVERS_LEVEL_TABLE_NAME))

        def receiversCount = sql.rows("SELECT COUNT(*) CPT FROM "+
                NoiseMapDatabaseParameters.DEFAULT_RECEIVERS_LEVEL_TABLE_NAME+" WHERE PERIOD = 'D'")

        assertEquals(688, receiversCount[0]["CPT"] as Integer)

        //Testing octave band output
        sql.execute("DROP TABLE IF EXISTS LW_RAILWAY_TERTS")
        sql.execute("CREATE TABLE LW_RAILWAY_TERTS AS SELECT * FROM LW_RAILWAY")
        sql.execute("DROP TABLE LW_RAILWAY")

        new Railway_Emission_from_Traffic().exec(connection,
                ["tableRailwayTraffic": "RAIL_TRAFFIC",
                 "tableRailwayTrack": "RAIL_SECTIONS",
                 "octaveOutput": "TRUE"
                ])

        // Test columns
        def fieldNamesOctave = JDBCUtilities.getColumnNames(connection, "LW_RAILWAY")
        def expectedOctave = ["PK_SECTION","THE_GEOM","DIR_ID","GS","HRAIL","CREF","HZD63","HZD125","HZD250",
                              "HZD500","HZD1000","HZD2000","HZD4000","HZD8000","HZE63","HZE125","HZE250","HZE500",
                              "HZE1000","HZE2000","HZE4000","HZE8000","HZN63","HZN125","HZN250","HZN500","HZN1000",
                              "HZN2000","HZN4000","HZN8000", "PK"]
        assertArrayEquals(expectedOctave.toArray(new String[expectedOctave.size()]),
                fieldNamesOctave.toArray(new String[fieldNamesOctave.size()]))

        // Test rows
        def tertsSize = sql.rows("SELECT COUNT(*) CPT FROM LW_RAILWAY_TERTS")
        def octaveSize = sql.rows("SELECT COUNT(*) CPT FROM LW_RAILWAY")
        assertEquals(tertsSize[0]["CPT"] as Integer, octaveSize[0]["CPT"] as Integer)

        // Test content
        def tertsbands = sql.rows("SELECT * FROM LW_RAILWAY_TERTS WHERE PK=1")
        def octaveLevel = sql.rows("SELECT * FROM LW_RAILWAY WHERE PK=1 ")
        def expectedOctaveLevel = 10*Math.log10(10**(tertsbands[0]["HZD50"]/10) +
                10**(tertsbands[0]["HZD63"]/10)  +
                10**(tertsbands[0]["HZD80"]/10))
        assertEquals(expectedOctaveLevel, octaveLevel[0]["HZD63"] as double, 0.001)

        // Testing speedup option: DIR_ID 1, 2 and 4 share the built-in train directivity
        // Keep the unmerged octave table to compute the expected merged levels
        sql.execute("CREATE TABLE LW_RAILWAY_REF AS SELECT * FROM LW_RAILWAY")
        sql.execute("DROP TABLE LW_RAILWAY")

        new Railway_Emission_from_Traffic().exec(connection,
                ["tableRailwayTraffic": "RAIL_TRAFFIC",
                 "tableRailwayTrack": "RAIL_SECTIONS",
                 "octaveOutput": "TRUE",
                 "speedup": "TRUE"
                ])

        // Test columns
        def fieldNamesSpeedup = JDBCUtilities.getColumnNames(connection, "LW_RAILWAY")
        assertArrayEquals(expectedOctave.toArray(new String[expectedOctave.size()]),
                fieldNamesSpeedup.toArray(new String[fieldNamesSpeedup.size()]))

        // The merge must reduce the number of source lines
        def speedupSize = sql.rows("SELECT COUNT(*) CPT FROM LW_RAILWAY")[0]["CPT"] as Integer
        assert(speedupSize.intValue() < (octaveSize[0]["CPT"] as Integer).intValue())

        // DIR_ID 2 and 4 must have been merged into DIR_ID 1
        def remainingMergedIds = sql.rows("SELECT DISTINCT DIR_ID FROM LW_RAILWAY WHERE DIR_ID IN (2, 4)")
        assertTrue(remainingMergedIds.isEmpty())

        // Sources with another directivity are copied unchanged
        for (dirId in [3, 5, 6]) {
            def refCount = sql.firstRow("SELECT COUNT(*) CPT FROM LW_RAILWAY_REF WHERE DIR_ID = ?", dirId)["CPT"] as Integer
            def speedupCount = sql.firstRow("SELECT COUNT(*) CPT FROM LW_RAILWAY WHERE DIR_ID = ?", dirId)["CPT"] as Integer
            assertEquals(refCount, speedupCount)
        }

        // The merged levels must be the power sum of the original DIR_ID 1, 2 and 4 sources
        def speedupBands = sql.rows("SELECT * FROM LW_RAILWAY WHERE PK=1")
        def periods = ["D", "E", "N"]
        def octaves = [63, 125, 250, 500, 1000, 2000, 4000, 8000]
        def refRows = sql.rows("""
                SELECT * FROM LW_RAILWAY_REF r
                WHERE r.PK_SECTION = ? AND r.HRAIL = ? AND r.GS = ? AND r.CREF = ?
                  AND r.DIR_ID IN (1, 2, 4)
                  AND ST_Equals(r.THE_GEOM, ?)
                """, speedupBands[0]["PK_SECTION"], speedupBands[0]["HRAIL"],
                speedupBands[0]["GS"], speedupBands[0]["CREF"], speedupBands[0]["THE_GEOM"])
        assertTrue(refRows.size() > 1)
        for (p in periods){
            for (o in octaves) {
                def fName = "HZ" + p + o
                def expectedPower = refRows.sum { row -> Math.pow(10.0, (row[fName] as double) / 10.0) }
                def expectedLevel = 10.0 * Math.log10(expectedPower)
                assertEquals(expectedLevel, speedupBands[0][fName] as double, 0.001)
            }
        }
    }

    @Test
    void testLdenFromEmission1khz() {

        new Import_File().exec(connection,
                ["pathFile" : TestNoiseModelling.getResource("ROADS2.shp").getPath()])

        new Road_Emission_from_Traffic().exec(connection,
                ["tableRoads": "ROADS2"])

        // select only 1khz band
        Sql sql = new Sql(connection)

        sql.execute("CREATE TABLE LW_ROADS2(pk serial primary key, the_geom geometry, HZD1000 double) as select pk, the_geom, HZd1000 from LW_ROADS")

        new Import_File().exec(connection,
                ["pathFile" : TestNoiseModelling.getResource("buildings.shp").getPath(),
                 "inputSRID": "2154",
                 "tableName": "buildings"])

        new Import_File().exec(connection,
                ["pathFile" : TestNoiseModelling.getResource("receivers.shp").getPath(),
                 "inputSRID": "2154",
                 "tableName": "receivers"])


        String res = new Noise_level_from_source().exec(connection,
                ["tableBuilding"   : "BUILDINGS",
                 "tableSources"   : "LW_ROADS2",
                 "tableReceivers": "RECEIVERS"])

        assertTrue(res.contains(NoiseMapDatabaseParameters.DEFAULT_RECEIVERS_LEVEL_TABLE_NAME))

        // fetch columns
        def fields = JDBCUtilities.getColumnNames(connection, NoiseMapDatabaseParameters.DEFAULT_RECEIVERS_LEVEL_TABLE_NAME)

        assertArrayEquals(["IDRECEIVER","PERIOD","THE_GEOM", "HZ1000", "LAEQ", "LEQ"].toArray(), fields.toArray())
    }

    @Test
    void testAtmosphericSettings() {

        Sql sql = new Sql(connection)

        sql.execute(
                $/CREATE TABLE SOURCES_EMISSION(
                      IDSOURCE INTEGER NOT NULL,
                      PERIOD VARCHAR,
                      HZ500 DOUBLE);    
        /$)

        sql.executeInsert("INSERT INTO SOURCES_EMISSION VALUES (1, 'D', 90.0), (1, 'E', 92.0), (1, 'N', 93.0);");

        new Atmospheric_Template().exec(connection, ["tableSourcesEmission": "SOURCES_EMISSION"])

        assertTrue(JDBCUtilities.tableExists(connection, "SOURCES_ATMOSPHERIC"))


        List<String> periods = JDBCUtilities.getUniqueFieldValues(connection, "SOURCES_ATMOSPHERIC", "PERIOD")

        ["D", "E", "N"].forEach {
            assertTrue(periods.contains(it))
        }
    }

    @Test
    void testAtmosphericSettingsNoSources() {


        assertFalse(JDBCUtilities.tableExists(connection, "SOURCES_ATMOSPHERIC"))

        new Atmospheric_Template().exec(connection, [:])

        assertTrue(JDBCUtilities.tableExists(connection, "SOURCES_ATMOSPHERIC"))

        List<String> periods = JDBCUtilities.getUniqueFieldValues(connection, "SOURCES_ATMOSPHERIC", "PERIOD")

        ["D", "E", "N"].forEach {
            assertTrue(periods.contains(it))
        }
    }


    @Test
    void testAtmosphericSettingsNoSourcesDutch() {


        assertFalse(JDBCUtilities.tableExists(connection, "SOURCES_ATMOSPHERIC"))

        new Atmospheric_Template().exec(connection, ["confDutchFraction": true])

        assertTrue(JDBCUtilities.tableExists(connection, "SOURCES_ATMOSPHERIC"))

        def gotWindRose = JDBCUtilities.getUniqueFieldValues(connection, "SOURCES_ATMOSPHERIC", "WINDROSE")

        assertTrue(gotWindRose.contains("DutchD"))
        assertTrue(gotWindRose.contains("DutchE"))
        assertTrue(gotWindRose.contains("DutchN"))
    }

    @Test
    void testNoiseEmissionFromPeriod() {
        new Import_File().exec(connection,
                ["pathFile" : TestNoiseModelling.getResource("ROADS2.shp").getPath()])

        // Create SOURCES_EMISSION table by splitting the LW_ROADS table old format period to separate lines

        Sql sql = new Sql(connection)
        sql.execute("DROP TABLE IF EXISTS SOURCES_EMISSION")
        sql.execute("CREATE TABLE SOURCES_EMISSION AS SELECT PK AS IDSOURCE, 'D' AS PERIOD," +
                " TV_D as TV, HV_D as HV, LV_SPD_D as LV_SPD, HV_SPD_D as HV_SPD," +
                " PVMT AS PVMT FROM ROADS2")
        sql.execute("INSERT INTO SOURCES_EMISSION SELECT PK AS IDSOURCE, 'E' AS PERIOD," +
                " TV_E as TV, HV_E as HV, LV_SPD_E as LV_SPD, HV_SPD_E as HV_SPD," +
                " PVMT AS PVMT FROM ROADS2")
        sql.execute("INSERT INTO SOURCES_EMISSION SELECT PK AS IDSOURCE, 'N' AS PERIOD," +
                " TV_N as TV, HV_N as HV, LV_SPD_N as LV_SPD, HV_SPD_N as HV_SPD," +
                " PVMT AS PVMT FROM ROADS2")

        // Convert to road emission
        String res = new Road_Emission_from_Traffic().exec(connection,
                ["tableRoads": "SOURCES_EMISSION"]).result

        // Check result table
        assertEquals("LW_ROADS", res)

        def fieldNames = JDBCUtilities.getColumnNames(connection, "LW_ROADS")

        // Output fields export period in a separate field now
        def gotPeriod = JDBCUtilities.getUniqueFieldValues(connection, "LW_ROADS", "PERIOD")
        assertEquals(3, gotPeriod.size())
        assertTrue(gotPeriod.contains("D"))
        assertTrue(gotPeriod.contains("E"))
        assertTrue(gotPeriod.contains("N"))

        LOGGER.info(Arrays.toString(fieldNames.toArray()))
    }


    /**
     * Test the generation and the parsing of the favourable propagation settings for the Netherlands
     * @throws SQLException
     * @throws IOException
     */
    @Test
    void testAtmosphericSettingsDutch() throws SQLException, IOException {

        new Import_File().exec(connection,
                ["pathFile" : TestNoiseModelling.getResource("ROADS2.shp").getPath()])

        new Import_File().exec(connection,
                ["pathFile" : TestNoiseModelling.getResource("receivers.shp").getPath(),
                 "inputSRID": "2154",
                 "tableName": "receivers"])
        // Create SOURCES_EMISSION table by splitting the LW_ROADS table old format period to separate lines

        Sql sql = new Sql(connection)
        sql.execute("DROP TABLE IF EXISTS SOURCES_EMISSION")
        sql.execute("CREATE TABLE SOURCES_EMISSION AS SELECT PK AS IDSOURCE, 'D' AS PERIOD," +
                " TV_D as TV, HV_D as HV, LV_SPD_D as LV_SPD, HV_SPD_D as HV_SPD," +
                " PVMT AS PVMT FROM ROADS2")
        sql.execute("INSERT INTO SOURCES_EMISSION SELECT PK AS IDSOURCE, 'E' AS PERIOD," +
                " TV_E as TV, HV_E as HV, LV_SPD_E as LV_SPD, HV_SPD_E as HV_SPD," +
                " PVMT AS PVMT FROM ROADS2")
        sql.execute("INSERT INTO SOURCES_EMISSION SELECT PK AS IDSOURCE, 'N' AS PERIOD," +
                " TV_N as TV, HV_N as HV, LV_SPD_N as LV_SPD, HV_SPD_N as HV_SPD," +
                " PVMT AS PVMT FROM ROADS2")

        // Convert to road emission
        String res = new Road_Emission_from_Traffic().exec(connection,
                ["tableRoads": "SOURCES_EMISSION"]).result

        // Check result table
        assertEquals("LW_ROADS", res)

        new Atmospheric_Template().exec(connection, ["tableSourcesEmission": "LW_ROADS", "confDutchFraction": true])

        assertTrue(JDBCUtilities.tableExists(connection, "SOURCES_ATMOSPHERIC"))

        def gotWindRose = JDBCUtilities.getUniqueFieldValues(connection, "SOURCES_ATMOSPHERIC", "WINDROSE")

        assertTrue(gotWindRose.contains("DutchD"))
        assertTrue(gotWindRose.contains("DutchE"))
        assertTrue(gotWindRose.contains("DutchN"))

        NoiseMapByReceiverMaker noiseMap = new NoiseMapByReceiverMaker("BUILDINGS",
                "LW_ROADS", "RECEIVERS");

        noiseMap.getSceneInputSettings().setPeriodAtmosphericSettingsTableName("SOURCES_ATMOSPHERIC")

        noiseMap.initialize(connection);

        DefaultTableLoader tableLoader = (DefaultTableLoader)noiseMap.getTableLoader()

        assertTrue(tableLoader.cnossosParametersPerPeriod.containsKey("D"))
        assertTrue(tableLoader.cnossosParametersPerPeriod.containsKey("E"))
        assertTrue(tableLoader.cnossosParametersPerPeriod.containsKey("N"))

        assertInstanceOf(DutchFavourableProbabilityFactory.DProbabilityGenerator.class ,tableLoader.cnossosParametersPerPeriod.get("D").getWindRose())
        assertInstanceOf(DutchFavourableProbabilityFactory.ENProbabilityGenerator.class ,tableLoader.cnossosParametersPerPeriod.get("E").getWindRose())
        assertInstanceOf(DutchFavourableProbabilityFactory.ENProbabilityGenerator.class ,tableLoader.cnossosParametersPerPeriod.get("N").getWindRose())

    }

    @Test
    void testRaysTableAndLineSourceSpacingRatio() {
        Double LINE_SOURCE_RATIO = 4.0

        def parameters = ["tableBuilding"             : "BUILDINGS",
                          "tableSources"              : "LW_ROADS",
                          "tableReceivers"            : "RECEIVERS",
                          "confReflOrder"             : 0,
                          "confDiffVertical"          : false,
                          "confDiffHorizontal"        : true]

        new Import_File().exec(connection,
                ["pathFile" : TestNoiseModelling.getResource("ROADS2.shp").getPath()])

        new Road_Emission_from_Traffic().exec(connection,
                ["tableRoads": "ROADS2"])

        new Import_File().exec(connection,
                ["pathFile" : TestNoiseModelling.getResource("buildings.shp").getPath(),
                 "inputSRID": "2154",
                 "tableName": "buildings"])

        new Import_File().exec(connection,
                ["pathFile" : TestNoiseModelling.getResource("receivers.shp").getPath(),
                 "inputSRID": "2154",
                 "tableName": "receivers"])

        Sql sql = new Sql(connection)

        new Noise_level_from_source().exec(connection,
                parameters)

        sql.execute("ALTER TABLE ${NoiseMapDatabaseParameters.DEFAULT_RECEIVERS_LEVEL_TABLE_NAME} RENAME TO " +
                "REFERENCE_RECEIVERS;" as String)

        parameters["confLineSourceSpacingRatio"] = LINE_SOURCE_RATIO

        new Noise_level_from_source().exec(connection, parameters)

        // Check if changing line space ratio does not change the noise level much
        def diffMax = sql.firstRow("SELECT AVG(ABS(a.LAEQ - b.LAEQ)) diffres FROM REFERENCE_RECEIVERS a," +
                "${NoiseMapDatabaseParameters.DEFAULT_RECEIVERS_LEVEL_TABLE_NAME} b WHERE a.IDRECEIVER = b.IDRECEIVER AND a.PERIOD = b.PERIOD")[0] as Double

        assertEquals(0, diffMax, 1.0)
    }

    /**
     * Check noise level stay the same with the receivers extent reduced to one receiver
     */
    @Test
    void testMinimalEnvelopeReceivers() {

        def parameters = ["tableBuilding"             : "BUILDINGS",
                          "tableSources"              : "LW_ROADS",
                          "tableReceivers"            : "RECEIVERS",
                          "confReflOrder"             : 0,
                          "confDiffVertical"          : false,
                          "confDiffHorizontal"        : true,
                          confMaxSrcDist : 150]

        new Import_File().exec(connection,
                ["pathFile" : TestNoiseModelling.getResource("ROADS2.shp").getPath()])

        new Road_Emission_from_Traffic().exec(connection,
                ["tableRoads": "ROADS2"])

        new Import_File().exec(connection,
                ["pathFile" : TestNoiseModelling.getResource("buildings.shp").getPath(),
                 "inputSRID": "2154",
                 "tableName": "buildings"])

        new Import_File().exec(connection,
                ["pathFile" : TestNoiseModelling.getResource("receivers.shp").getPath(),
                 "inputSRID": "2154",
                 "tableName": "receivers"])

        new Set_Height().exec(connection, [tableName: "RECEIVERS", height: 4, ])

        Sql sql = new Sql(connection)

        new Noise_level_from_source().exec(connection,
                parameters)

        sql.execute("ALTER TABLE ${NoiseMapDatabaseParameters.DEFAULT_RECEIVERS_LEVEL_TABLE_NAME} RENAME TO " +
                "REFERENCE_RECEIVERS;" as String)

        // Now keep only one receiver

        sql.execute("DELETE FROM RECEIVERS WHERE PK <> 419" as String)

        new Noise_level_from_source().exec(connection, parameters)

        // Check if the extent change does not change the evaluated noise level
        def diffMax = sql.firstRow("SELECT MAX(ABS(a.LAEQ - b.LAEQ)) diffres FROM REFERENCE_RECEIVERS a," +
                "${NoiseMapDatabaseParameters.DEFAULT_RECEIVERS_LEVEL_TABLE_NAME} b WHERE a.IDRECEIVER = b.IDRECEIVER AND a.PERIOD = b.PERIOD")[0] as Double

        assertEquals(0, diffMax, 0.1)
    }
}
