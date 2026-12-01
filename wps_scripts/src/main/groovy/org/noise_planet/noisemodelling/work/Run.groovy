package org.noise_planet.noisemodelling.work

import groovy.sql.Sql
import org.h2.Driver
import org.h2gis.functions.factory.H2GISFunctions
import org.h2gis.utilities.JDBCUtilities
import org.h2gis.utilities.TableLocation
import org.noise_planet.noisemodelling.wps.Dynamic.Flow_2_Noisy_Vehicles
import org.noise_planet.noisemodelling.wps.Import_and_Export.Import_Asc_File
import org.noise_planet.noisemodelling.wps.Acoustic_Tools.DynamicIndicators
import org.noise_planet.noisemodelling.wps.Database_Manager.Add_Primary_Key
import org.noise_planet.noisemodelling.wps.Geometric_Tools.Set_Height
import org.noise_planet.noisemodelling.wps.Import_and_Export.Import_File
import org.noise_planet.noisemodelling.wps.Import_and_Export.Export_Table
import org.noise_planet.noisemodelling.wps.Import_and_Export.Import_OSM
import org.noise_planet.noisemodelling.wps.Dynamic.Noise_From_Attenuation_Matrix
import org.noise_planet.noisemodelling.wps.NoiseModelling.Noise_level_from_source


import java.sql.Connection
import java.sql.DriverManager
import java.time.LocalTime
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.nio.file.Files;
import java.nio.file.Paths;

class Run {

    // Signature (source points + receivers) of the attenuation matrix currently stored in RECEIVERS_LEVEL
    static String attenuationSignature = null

    /**
     * The attenuation matrix only depends on the source points (road geometry and grid step), the receivers,
     * buildings, DEM and propagation settings, not on the traffic. It is computed for the first road file and
     * reused for the next ones as long as the source points and the receivers are unchanged.
     */
    static String computeAttenuationSignature(Connection connection) {
        Sql sql = new Sql(connection)
        String sources = sql.firstRow("SELECT COUNT(*) || ':' || SUM(PK * ST_X(THE_GEOM)) || ':' || SUM(PK * ST_Y(THE_GEOM)) AS SIG FROM SOURCES_0DB").SIG
        String receivers = sql.firstRow("SELECT COUNT(*) || ':' || SUM(PK * ST_X(THE_GEOM)) || ':' || SUM(PK * ST_Y(THE_GEOM)) || ':' || SUM(PK * ST_Z(THE_GEOM)) AS SIG FROM RECEIVERS").SIG
        return sources + "|" + receivers
    }

    public static void main(String[] args) {
        //Import_OSM("Paris_osm.osm.pbf")
        RunParis("/home/gao/Downloads/Noise/Paris/3_18/Roads", "output_poisson","2025_03_17_22_57", "2025_03_18_22_54")
        //Backgroundnoise("/home/gao/Downloads/Noise/Paris/data/Roads_hourly_20250318")
    }

    static void RunParis(String folderPath, String outfolder, String start_input, String end_input){

        String dbName = "file:///home/gao/noise_modeling_database"
        Connection connection;
        File dbFile = new File(URI.create(dbName));
        String databasePath = "jdbc:h2:" + dbFile.getAbsolutePath() + ";AUTO_SERVER=TRUE";
        Driver.load();
        connection = DriverManager.getConnection(databasePath, "", "");
        H2GISFunctions.load(connection);
        // Define start and end times
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy_MM_dd_HH_mm");
        LocalDateTime start = LocalDateTime.parse(start_input, formatter);
        LocalDateTime end = LocalDateTime.parse(end_input, formatter);

        new Import_File().exec(connection,
                ["pathFile" :  "/home/gao/Downloads/Noise/Paris/data/building.shp",
                 "inputSRID": "2154",
                 "tableName": "BUILDINGS"])

        new Import_Asc_File().exec(connection,
                ["pathFile" : '/home/gao/Downloads/Noise/Paris/data/paris_dem.asc',
                 "inputSRID": "2154"])

        // Import the receivers (or generate your set of receivers using Regular_Grid script for example)
        new Import_File().exec(connection,
                ["pathFile" : "/home/gao/Downloads/Noise/Paris/data/Receivers.shp",
                 "inputSRID": "2154",
                 "tableName": "RECEIVERS"])

        // Set a height to the receivers at 4 m
        new Set_Height().exec(connection,
                [ "tableName":"RECEIVERS",
                  "height": 4
                ])

        // Loop every 3 minutes
        while (!start.isAfter(end)) {
            String timeStr = start.format(formatter);
            String roadName = "Road_" + timeStr;
            String shpPath = folderPath + "/" + roadName + ".shp";

            // Check if shapefile exists
            if (Files.exists(Paths.get(shpPath))) {
                RunDynamicFlow(outfolder, roadName, "Poisson", 5, 180, "0");
            } else {
                System.out.println("⚠️ Shapefile not found, skipped: " + shpPath);
            }

            // Increase time by 3 minutes
            start = start.plus(3, ChronoUnit.MINUTES);
        }
    }

    static void RunDynamicFlow(String folder, String File_name,String method, int grid, int duration, String name){
        String dbName = "file:///home/gao/noise_modeling_database"
        Connection connection;
        File dbFile = new File(URI.create(dbName));
        String databasePath = "jdbc:h2:" + dbFile.getAbsolutePath() + ";AUTO_SERVER=TRUE";
        Driver.load();
        connection = DriverManager.getConnection(databasePath, "", "");
        H2GISFunctions.load(connection);

        new Import_File().exec(connection,
                ["pathFile" :  "/home/gao/Downloads/Noise/Paris/data/building.shp",
                 "inputSRID": "2154",
                 "tableName": "BUILDINGS"])

        new Import_File().exec(connection,
                ["pathFile" : String.format('/home/gao/Downloads/Noise/Paris/3_18/Roads/%s.shp',File_name),
                 "inputSRID": "2154",
                 "tableName" : "ROADS"])

        // (optional) Add a primary key to the road network
        new Add_Primary_Key().exec(connection,
                ["pkName" :"PK",
                 "tableName": "ROADS"])

        // From the network with traffic flow to individual trajectories with associated Lw using the Poisson method
        // This method place the vehicles on the network according to the traffic flow following a poisson law
        // It keeps a coherence in the time series of the noise level
        // save start time
        System.out.println("Start Flow_2_Noisy_Vehicles! Current time: " + LocalTime.now());
        new Flow_2_Noisy_Vehicles().exec(connection,
                ["tableRoads": "ROADS",
                 "method": method,
                 "timestep": 1,
                 "gridStep" : grid,
                 //duration plus 1 when PROBA
                 "duration" : duration])


        String signature = computeAttenuationSignature(connection)
        boolean matrixExists = JDBCUtilities.tableExists(connection, TableLocation.parse("RECEIVERS_LEVEL"))
        if (matrixExists && signature == attenuationSignature) {
            System.out.println("Reuse attenuation matrix RECEIVERS_LEVEL. Current time: " + LocalTime.now())
        }
        else {
            System.out.println("Start Noise_level_from_source! Current time: " + LocalTime.now())

        // Compute the attenuation noise level from the network sources (SOURCES_0DB) to the receivers
        System.out.println("Start Noise_level_from_source! Current time: " + LocalTime.now());
        new Noise_level_from_source().exec(connection,
                ["tableBuilding"   : "BUILDINGS",
                 "tableSources"   : "SOURCES_0DB",
                 "tableReceivers": "RECEIVERS",
                 "tableDEM": "DEM",
                 "confReflOrder": 1,
                 "confMaxReflDist": 1000,
                 "confMaxSrcDist" : 1000,
                 "confDiffHorizontal" : true,
                 "confDiffVertical" : true,
                 "confExportSourceId": true,
                 "confSkipLday":true,
                 "confSkipLevening":true,
                 "confSkipLnight":true,
                 "confSkipLden":true,
                 "confHumidity": 55,
                 "confTemperature": 8
                ])
            attenuationSignature = signature
        }

        System.out.println("Start Noise_From_Attenuation_Matrix! Current time: " + LocalTime.now());
        new Noise_From_Attenuation_Matrix().exec(connection,
                ["lwTable"   : "LW_DYNAMIC_GEOM",
                 "attenuationTable"   : "LDAY_GEOM",
                 "outputTable"   : "LT_GEOM"
                ])

        System.out.println("End Noise_From_Attenuation_Matrix! Current time: " + LocalTime.now());
        new Export_Table().exec(connection, [
                "exportPath"    : String.format('/home/gao/Downloads/Noise/Paris/%s/%s_%s_%s_LDAY_GEOM_%s.csv',folder,File_name, method, duration, name),
                "tableToExport" : "LT_GEOM"
        ])

        // This step is optional, it compute the LEQA, LEQ, L10, L50 and L90 at each receiver from the table LT_GEOM
        new DynamicIndicators().exec(connection,
                ["tableName"   : "LT_GEOM",
                 "columnName"   : "LEQA"
                ])

        connection.close();
    }

    static void PrintLW(String File_name,String method, int grid, int duration, String name){
        String dbName = "file:///home/gao/noise_modeling_database"
        Connection connection;
        File dbFile = new File(URI.create(dbName));
        String databasePath = "jdbc:h2:" + dbFile.getAbsolutePath() + ";AUTO_SERVER=TRUE";
        Driver.load();
        connection = DriverManager.getConnection(databasePath, "", "");
        H2GISFunctions.load(connection);

        new Import_File().exec(connection,
                ["pathFile" :  "/home/gao/Downloads/Noise/Paris/data/building.shp",
                 "inputSRID": "2154",
                 "tableName": "BUILDINGS"])

        new Import_File().exec(connection,
                ["pathFile" : String.format('/home/gao/Downloads/Noise/Paris/3_18/Roads/%s.shp',File_name),
                 "inputSRID": "2154",
                 "tableName" : "ROADS"])

        // (optional) Add a primary key to the road network
        new Add_Primary_Key().exec(connection,
                ["pkName" :"PK",
                 "tableName": "ROADS"])

        // Import the receivers (or generate your set of receivers using Regular_Grid script for example)
        new Import_File().exec(connection,
                ["pathFile" : "/home/gao/Downloads/Noise/Paris/data/Receivers.shp",
                 "inputSRID": "2154",
                 "tableName": "RECEIVERS"])

        // Set a height to the receivers at 1.5 m
        new Set_Height().exec(connection,
                [ "tableName":"RECEIVERS",
                  "height": 4
                ])

        // From the network with traffic flow to individual trajectories with associated Lw using the Poisson method
        // This method place the vehicles on the network according to the traffic flow following a poisson law
        // It keeps a coherence in the time series of the noise level
        // save start time
        System.out.println("Start Flow_2_Noisy_Vehicles! Current time: " + LocalTime.now());
        new Flow_2_Noisy_Vehicles().exec(connection,
                ["tableRoads": "ROADS",
                 "method": method,
                 "timestep": 1,
                 "gridStep" : grid,
                 //duration plus 1 when PROBA
                 "duration" : duration])

        // Compute the noise level from the moving vehicles to the receivers
        new Export_Table().exec(connection, [
                "exportPath"    : String.format('/home/gao/Downloads/Noise/Paris/output/%s_%s_LW_GEOM_%s.csv',File_name, method, name),
                "tableToExport" : "LW_DYNAMIC_GEOM"
        ])

        connection.close();
    }

    static void Import_OSM(String File_name) {
        String dbName = "file:///home/gao/noise_modeling_database"
        Connection connection;
        File dbFile = new File(URI.create(dbName));
        String databasePath = "jdbc:h2:" + dbFile.getAbsolutePath() + ";AUTO_SERVER=TRUE";
        Driver.load();
        connection = DriverManager.getConnection(databasePath, "", "");
        H2GISFunctions.load(connection);

        // Import Buildings for your study area
        new Import_OSM().exec(connection,
                ["pathFile" : String.format("/home/gao/Downloads/Noise/Paris/3_18/Paris_osm/%s", File_name),
                 "inputSRID": "2154",
                "ignoreBuilding": 1,
                "ignoreGround": 1])

        connection.close();

    }

    static void Backgroundnoise(String folderPath) {

        String dbName = "file:///home/gao/noise_modeling_database"
        Connection connection;
        File dbFile = new File(URI.create(dbName));
        String databasePath = "jdbc:h2:" + dbFile.getAbsolutePath() + ";AUTO_SERVER=TRUE";
        Driver.load();
        connection = DriverManager.getConnection(databasePath, "", "");
        H2GISFunctions.load(connection);

        // Static layers
        new Import_File().exec(connection,
                [
                        "pathFile":"/home/gao/Downloads/Noise/Paris/data/building.shp",
                        "inputSRID":"2154",
                        "tableName":"BUILDINGS"
                ]);

        new Import_Asc_File().exec(connection,
                [
                        "pathFile":"/home/gao/Downloads/Noise/Paris/data/paris_dem.asc",
                        "inputSRID":"2154"
                ]);

        new Import_File().exec(connection,
                [
                        "pathFile":"/home/gao/Downloads/Noise/Paris/data/Receivers_selected.shp",
                        "inputSRID":"2154",
                        "tableName":"RECEIVERS"
                ]);

        new Set_Height().exec(connection,
                [
                        "tableName":"RECEIVERS",
                        "height":4
                ]);

        // Hourly traffic files
        for (int hour = 0; hour < 24; hour++) {

            String roadName =
                    String.format(
                            "Roads_updated_slope_20250318_%02dh",
                            hour
                    );

            String shpPath =
                    folderPath + "/" + roadName + ".shp";

            if (Files.exists(Paths.get(shpPath))) {

                System.out.println(
                        "Running hour "
                                + hour
                                + " : "
                                + shpPath
                );

                RunDynamicFlow(
                        roadName,
                        "Poisson",
                        20,
                        3600,
                        "0"
                );

            } else {

                System.out.println(
                        "⚠️ Shapefile not found: "
                                + shpPath
                );
            }
        }
    }
    }