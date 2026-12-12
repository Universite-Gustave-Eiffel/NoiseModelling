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

 /**
 * @Author Pierre Aumond,  Univ Gustave Eiffel
 * @Author Adrien Le Bellec,  Univ Gustave Eiffel
 * @Author Olivier Chiello, Univ Gustave Eiffel
 */

package org.noise_planet.noisemodelling.scripts.NoiseModelling

import groovy.sql.Sql
import org.h2gis.utilities.GeometryMetaData
import org.h2gis.utilities.GeometryTableUtilities
import org.h2gis.utilities.SpatialResultSet
import org.h2gis.utilities.TableLocation
import org.h2gis.utilities.dbtypes.DBUtils
import org.h2gis.utilities.wrapper.ConnectionWrapper
import org.noise_planet.noisemodelling.jdbc.EmissionTableGenerator
import org.noise_planet.noisemodelling.jdbc.utils.DataBaseUtilities
import org.noise_planet.noisemodelling.jdbc.railway.RailWayLWIterator;
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import java.sql.Connection
import java.sql.PreparedStatement
import java.sql.SQLException
import java.sql.Statement


title = 'Compute railway emission lines sources from vehicle, traffic table AND section table.'
description = '&#10145;&#65039; Compute railway emission lines sources from Day, Evening and Night traffic flow rate and speed estimates (specific format, see input details). </br>' +
              '<hr>' +
              '&#x2705; The output table is called <b>LW_RAILWAY</b> and will contain the columns pk_section, the_geom, dir_id, gs, hrail, cref'

inputs = [
        tableRailwayTraffic: [
                name : 'Railway traffic table name',
                title : 'Railway traffic table name',
                description : '<b>Name of the Rail traffic table.</b>  </br><br>' +
                        'This function recognize the following columns (* mandatory): </br><ul>' +
                        '<li><b>IDTRAFFIC</b>* : A traffic identifier (PRIMARY KEY) (INTEGER) </li>' +
                        '<li><b>IDSECTION</b>* : A section identifier, referring to RAIL_SECTIONS table (INTEGER)</li>' +
                        '<li><b>TRAINTYPE</b>* : Type of vehicle, listed in the <a href="https://github.com/Universite-Gustave-Eiffel/NoiseModelling/blob/4.X/noisemodelling-emission/src/main/resources/org/noise_planet/noisemodelling/emission/Rail_Train_SNCF_2021.json" target="_blank">Rail_Train_SNCF_2021</a> file (mainly for french SNCF) (STRING)</li>' +
                        '<li><b>TRAINSPD</b>* : Maximum Train speed (in km/h) (DOUBLE)</li>' +
                        '<li><b>TDAY</b>, <b>TEVENING</b> and <b>TNIGHT</b> : Hourly average train count (6-18h)(18-22h)(22-6h) (INTEGER)</li></ul>',
                type: String.class
        ],
        tableRailwayTrack  : [
                name : 'RailWay Geom table name',
                title : 'RailWay Track table name',
                description : '<b>Name of the Railway Track table.</b> </br><br>' +
                        'This function recognize the following columns (* mandatory): </br><ul>' +
                        '<li><b>IDSECTION</b>* : A section identifier (PRIMARY KEY) (INTEGER)</li>' +
                        '<li><b>NTRACK</b> : Number of tracks (INTEGER). Optional: when the column is absent, two tracks are assumed. If present, it must be a positive integer; NULL is rejected.</li>' +
                        '<li><b>TRACKSPD</b>* : Maximum speed on the section (in km/h) (DOUBLE)</li>' +
                        '<li><b>TRANSFER</b> : Track transfer function identifier, e.g. "SNCF5" or "EU7" (VARCHAR)</li>' +
                        '<li><b>ROUGHNESS</b> : Rail roughness identifier, e.g. "SNCF1" or "EU3" (VARCHAR)</li>' +
                        '<li><b>IMPACT</b> : Impact noise coefficient identifier, e.g. "SNCF1" or "EU1", empty for none (VARCHAR)</li>' +
                        '<li><b>CURVATURE</b> : Listed code describing the curvature of the section (INTEGER)</li>' +
                        '<li><b>BRIDGE</b> : Bridge transfer function identifier, e.g. "EU3", empty for none (VARCHAR)</li>' +
                        '<li><b>COMSPD</b> : Commercial speed on the section (in km/h) (DOUBLE)</li>' +
                        '<li><b>PLATFORM</b> : Railway platform identifier, listed in the RailwayPlatforms.json file, e.g. "DEFAULT", "SNCF" or "SNCF_LGV" (VARCHAR, optional). If absent or empty, the DEFAULT platform is used. This input only affects emission and propagation calculations; it does not modify the site topography or its land cover. To update those, use the Enrich Landcover with railways and Enrich DEM with railways blocks</li>' +
                        '<li><b>GS</b> : Ground factor between the rails from 0 (hard) to 1 (soft) (DOUBLE, optional). Overrides the platform g3 value. If absent or null, the selected platform g3 is used (1 for DEFAULT)</li>' +
                        '<li><b>ISTUNNEL</b> : Indicates whether the section is a tunnel or not (0 = no / 1 = yes) (BOOLEAN) </li></ul>',
                type: String.class
        ],
        vehicleDataFile : [
                name : 'Railway vehicle data file',
                title : 'Railway vehicle data file',
                description : 'URL of the railway vehicle data file in CNOSSOS format (json). By default, the file provided with NoiseModelling is used.',
                type: String.class,
                min: 0, max: 1
        ],
        trainSetDataFile : [
                name : 'Railway train set data file',
                title : 'Railway train set data file',
                description : 'URL of the railway train set data file in CNOSSOS format (json). By default, the file provided with NoiseModelling is used.',
                type: String.class,
                min: 0, max: 1
        ],
        railwayEmissionDataFile : [
                name : 'Railway emission data file',
                title : 'Railway emission data file',
                description : 'URL of the railway emission data file in CNOSSOS format (json). By default, the file provided with NoiseModelling is used.',
                type: String.class,
                min: 0, max: 1
        ],
        railwayPlatformDataFile : [
                name : 'Railway platform data file',
                title : 'Railway platform data file',
                description : 'URL of the railway platform data file in CNOSSOS format (json). By default, the file provided with NoiseModelling is used.',
                type: String.class,
                min: 0, max: 1
        ],
        octaveOutput : [
                name: 'Output table in octaves, not terts',
                title: 'Output table in octaves',
                description: 'Generate the output table with emissions per octave band, not per third octave band.',
                type: Boolean.class,
                min: 0, max: 1,
                default: false
        ],
        speedup : [
                name: 'Speedup propagation calculation',
                title: 'Speedup propagation calculation',
                description: 'Generate the output table by merging the sources that share the same source height and the built-in CNOSSOS train directivity. DIR_ID 1, 2 and 4 are summed into DIR_ID 1. This option is only valid when Noise_level_from_source uses the built-in train directivity: do not use it with a custom `tableSourceDirectivity`, as the merged power would be associated with the wrong directivity profile. Requires `octaveOutput=TRUE`.',
                type: Boolean.class,
                min: 0, max: 1,
                default: false
        ]
]

outputs = [
        result: [
                name: 'Result output string',
                title: 'Result output string',
                description: 'This type of result does not allow the blocks to be linked together.',
                type: String.class
        ]
]


// main function of the script
def exec(Connection connection, input) {
    Logger LOGGER = LoggerFactory.getLogger("Railway_Emission_from_Traffic")

    //Need to change the ConnectionWrapper to WpsConnectionWrapper to work under postGIS database
    connection = new ConnectionWrapper(connection)

    // print to command window
    LOGGER.info('Start : Railway Emission from DEN')

    // -------------------
    // Get every inputs
    // -------------------

    String sources_geom_table_name = input['tableRailwayTrack'] as String
    // do it case-insensitive
    sources_geom_table_name = sources_geom_table_name.toUpperCase()

    int sridSources = GeometryTableUtilities.getSRID(connection, TableLocation.parse(sources_geom_table_name))
    if (!DataBaseUtilities.isSridMetric(connection, sridSources)) throw new IllegalArgumentException("Error : Please use a metric projection for " + sources_geom_table_name + ".")
    if (sridSources == 0) throw new IllegalArgumentException("Error : The table " + sources_geom_table_name + " does not have an associated spatial reference system. (missing prj file on import ?)")

    String sources_table_traffic_name = input['tableRailwayTraffic'] as String
    // do it case-insensitive
    sources_table_traffic_name = sources_table_traffic_name.toUpperCase()

    //Get the geometry field of the source table
    TableLocation sourceTableIdentifier = TableLocation.parse(sources_geom_table_name)
    List<String> geomFields = GeometryTableUtilities.getGeometryColumnNames(connection, sourceTableIdentifier)
    if (geomFields.isEmpty()) {
        throw new SQLException(String.format("The table %s does not exists or does not contain a geometry field", sourceTableIdentifier))
    }


    // -------------------
    // Init table LW_RAIL
    // -------------------


    // Create a sql connection to interact with the database in SQL
    Sql sql = new Sql(connection)

    // Get size of the table (number of rail segments
    PreparedStatement st = connection.prepareStatement("SELECT COUNT(*) AS total FROM " + sources_geom_table_name)
    SpatialResultSet rs1 = st.executeQuery().unwrap(SpatialResultSet.class)

    while (rs1.next()) {
        nSection = rs1.getInt("total")
        System.println('The table Rail Geom has ' + nSection + ' rail segments.')
    }
    // Collect optional fields for input JSON
    String vehicleDataFile = RailWayLWIterator.RAILWAY_VEHICLES_CNOSSOS_JSON
    if (input['vehicleDataFile'] != null && !(input['vehicleDataFile'] as String).trim().isEmpty()) {
        vehicleDataFile = input['vehicleDataFile'] as String
    }
    String trainSetDataFile = RailWayLWIterator.RAILWAY_TRAINSETS_JSON
    if (input['trainSetDataFile'] != null && !(input['trainSetDataFile'] as String).trim().isEmpty()) {
        trainSetDataFile = input['trainSetDataFile'] as String
    }
    String railwayEmissionDataFile = RailWayLWIterator.RAILWAY_EMISSION_CNOSSOS_JSON
    if (input['railwayEmissionDataFile'] != null && !(input['railwayEmissionDataFile'] as String).trim().isEmpty()) {
        railwayEmissionDataFile = input['railwayEmissionDataFile'] as String
    }
    String railwayPlatformDataFile = RailWayLWIterator.RAILWAY_PLATFORMS_JSON
    if (input['railwayPlatformDataFile'] != null && !(input['railwayPlatformDataFile'] as String).trim().isEmpty()) {
        railwayPlatformDataFile = input['railwayPlatformDataFile'] as String
    }
    Boolean octaveOutput = false;
    if (input['octaveOutput'] != null) {
        octaveOutput = input['octaveOutput'] as Boolean
    }
    Boolean speedup = false;
    if (input['speedup'] != null) {
        speedup = input['speedup'] as Boolean
    }
    if (speedup && !octaveOutput) {
        throw new IllegalArgumentException("Error : to speed up the propagation calculation, you need to also set octaveOutput = TRUE")
    }

    String outputtable = "LW_RAILWAY"
    String outputtable_temp = outputtable
    if (speedup) {
        outputtable_temp = outputtable + "_T" //reminder: do not use _TEMP as table name
    }

    EmissionTableGenerator.makeTrainLWTable(connection, sources_geom_table_name, sources_table_traffic_name,
            outputtable_temp, "HZ", vehicleDataFile, trainSetDataFile, railwayEmissionDataFile,
            railwayPlatformDataFile, octaveOutput)

    if (speedup) {
        Statement stmt = connection.createStatement()
        stmt.execute("DROP TABLE IF EXISTS " + outputtable)

        def frequencies = [63, 125, 250, 500, 1000, 2000, 4000, 8000]
        def periods = ['D', 'E', 'N']
        // Merge ROLLING, TRACTIONA and AERODYNAMICA (DIR_ID 1, 2 and 4): they share
        // the same source height and the same built-in CNOSSOS train directivity.
        // This is only valid with the built-in train directivity. A custom
        // tableSourceDirectivity can assign different profiles to these identifiers,
        // so this option must not be used with custom directivity.
        StringBuilder sqlString = new StringBuilder();
        sqlString.append("CREATE TABLE " + outputtable + " AS SELECT ");
        sqlString.append("PK_SECTION, THE_GEOM, ");
        sqlString.append("1 AS DIR_ID,");
        sqlString.append("GS,");
        sqlString.append("HRAIL,");
        sqlString.append("CREF,");
        for (p in periods) {
            for (f in frequencies){
                sqlString.append("10*log10(SUM(power(10,HZ").append(p).append(f).append("/10))) as HZ").append(p).append(f).append(",");
            }
        }
        sqlString.append("min(PK) as PK");
        sqlString.append(" FROM ");
        sqlString.append(outputtable_temp);
        sqlString.append(" WHERE DIR_ID in (1, 2, 4) ");
        sqlString.append("GROUP BY PK_SECTION, GS, HRAIL, CREF, THE_GEOM;");

        stmt.execute(sqlString.toString());

        //All other sources have their specific height, or directivity function
        sqlString = new StringBuilder();
        sqlString.append("INSERT INTO ").append(outputtable);
        sqlString.append(" SELECT PK_SECTION, THE_GEOM, DIR_ID, GS, HRAIL, CREF, ");
        for (p in periods) {
            for (f in frequencies) {
                sqlString.append("HZ").append(p).append(f).append(",")
            }
        }
        sqlString.append("PK");
        sqlString.append(" FROM ");
        sqlString.append(outputtable_temp);
        sqlString.append(" WHERE DIR_ID NOT in (1, 2, 4);");

        stmt.execute(sqlString.toString());

        stmt.execute("DROP TABLE " + outputtable_temp)

        // add primary key
        stmt.execute("ALTER TABLE " + outputtable + " ALTER COLUMN PK INT NOT NULL;")
        stmt.execute("ALTER TABLE " + outputtable + " ADD PRIMARY KEY (PK);")
    }

    TableLocation alterTable = TableLocation.parse("LW_RAILWAY", DBUtils.getDBType(connection))
    GeometryMetaData metaData = GeometryTableUtilities.getMetaData(connection, alterTable, "THE_GEOM");
    metaData.setSRID(sridSources);
    sql.execute(String.format("ALTER TABLE %s ALTER COLUMN %s %s USING ST_SetSRID(%s,%d)", alterTable, "THE_GEOM",
            metaData.getSQL(), "THE_GEOM" , metaData.getSRID()))

    resultString = "Calculation Done ! The table LW_RAILWAY has been created."
    if (speedup) {
        resultString += " Speedup enabled: DIR_ID 2 and 4 were merged into DIR_ID 1. Use only with the built-in train directivity (no tableSourceDirectivity)."
    }

    // print to command window
    System.out.println('\nResult : ' + resultString)
    System.out.println('End : LW_RAILWAY from Emission')
    // System.out.println('Duration : ' + TimeCategory.minus(new Date(), start))

    // print to WPS Builder
    return resultString

}
