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
 * @Author Pierre Aumond, Université Gustave Eiffel
 * @Author Valentin Le Bescond, Université Gustave Eiffel, Ghent University
 */

package org.noise_planet.noisemodelling.scripts.Dynamic

import groovy.sql.Sql
import groovy.time.TimeCategory
import org.h2gis.utilities.GeometryTableUtilities
import org.h2gis.utilities.JDBCUtilities
import org.h2gis.utilities.SpatialResultSet
import org.h2gis.utilities.TableLocation
import org.h2gis.utilities.wrapper.ConnectionWrapper
import org.locationtech.jts.geom.*
import org.noise_planet.noisemodelling.emission.road.cnossosvar.RoadVehicleCnossosvar
import org.noise_planet.noisemodelling.emission.road.cnossosvar.RoadVehicleCnossosvarParameters
import org.noise_planet.noisemodelling.jdbc.utils.DataBaseUtilities
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import java.security.InvalidParameterException
import java.sql.Connection
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.sql.SQLException
import java.util.stream.Collectors

title = 'From Road traffic flows to noisy individual vehicles'
description = 'Calculates individual vehicle position and noise level based on average traffic flows.' +
        '</br> </br> <b> A first output table is called : SOURCES_GEOM </b> which is needed to compute the Noise Attenuation Matrix' +
        'and contain : </br>' +
        '-  <b> IDSOURCE </b> : an identifier (INTEGER, PRIMARY KEY). </br>' +
        '-  <b> ROAD_ID </b> : id link to the road segment (INTEGER). </br>' +
        '-  <b> THE_GEOM </b> : the 3D geometry of the sources (POINT). </br> ' +
        '</br> </br> <b> The output table is called : SOURCES_EMISSION </b> ' +
        'and contain : </br>' +
        '-  <b> PK </b> : an identifier (INTEGER, PRIMARY KEY). </br>' +
        '-  <b> IDSOURCE </b> : link to the source point (INTEGER). </br>' +
        '-  <b> PERIOD </b> : The TIMESTAMP iteration (VARCHAR).</br>' +
        '-  <b> HZ63, HZ125, HZ250, HZ500, HZ1000,HZ2000, HZ4000, HZ8000 </b> : 8 columns giving the instantaneous emission sound level for each octave band (FLOAT).'

inputs = [
        tableRoads    : [name : 'Roads table name', title: 'Roads table name', description: "<b>Name of the Roads table.</b>  </br>  " +
                "<br>  The table shall contain : </br>" +
                "- <b> PK </b> : an identifier. It shall be a primary key (INTEGER, PRIMARY KEY)<br/>" +
                "- <b> LV_D </b> : Hourly average light and heavy vehicle count (DOUBLE)<br/>" +
                "- <b> HGV_D </b> :  Hourly average heavy vehicle count (DOUBLE)<br/>" +
                "- <b> LV_SPD_D </b> :  Hourly average light vehicle speed (DOUBLE)<br/>" +
                "- <b> HGV_SPD_D </b> :  Hourly average heavy vehicle speed  (DOUBLE)<br/>" +
                "- <b> PVMT </b> :  CNOSSOS road pavement identifier (ex: NL05) (VARCHAR)" +
                "</br> </br> <b> This table can be generated from the WPS Block 'Import_OSM'. </b>.", type: String.class],

        method : [name : 'Selected Method',
                  title : "Selected Method",
                  description : "</br>Two methods are available : " +
                    "</br> - PROBA : Probabilistic representation of vehicle appearances for each time step (quicker, but sacrifices temporal coherence) <b>Aumond, P., Jacquesson, L., & Can, A. (2018). Probabilistic modeling framework for multisource sound mapping. Applied Acoustics, 139, 34-43. </b>." +
                     "</br> - TNP : Simplified vehicle movements (slower, but maintaining temporal coherence) <b>De Coensel, B.; Brown, A.L.; Tomerini, D. A road traffic noise pattern simulation model that includes distributions of vehicle sound power levels. Appl. Acoust. 2016, 111, 170–178. </b>.",
                  allowedValues: ['TNP', 'PROBA'],
                  type: String.class],

        timestep : [name : 'timestep',
                    title : "timestep",
                    description : "Number of iterations. Timestep in sec.",
                    default : 1,
                    type: Double.class],

        gridStep : [name : 'gridStep',
                    title : "gridStep",
                    description : "Distance between location of vehicle along the network in meters.",
                    default : 10,
                    type: Integer.class],

        duration: [name       : 'duration', title: 'duration in sec.',
                   description: 'Number of seconds to compute (INTEGER).',
                   default    : 60,
                   type       : Integer.class],
        confTemperature         : [
                name       : 'Temperature',
                title      : 'Air temperature',
                description: '&#127777; Air temperature (°C)',
                default    : 20,
                type       : Double.class
        ]
]

outputs = [
        result: [
                name       : 'Generated table name',
                title      : 'Generated table name',
                description: 'Name of the generated table. Can be used as the input of other process.',
                type       : String.class
        ]
]


// main function of the script
def exec(Connection connection, input) {

    Logger logger = LoggerFactory.getLogger("Flow_2_Noisy_Vehicles")
    //Need to change the ConnectionWrapper to WpsConnectionWrapper to work under postGIS database
    connection = new ConnectionWrapper(connection)

    // Open sql connection to communicate with the database
    Sql sql = new Sql(connection)

    // output string, the information given back to the user
    String resultString = null

    // print to command window
    logger.info('Start : Traffic Probabilistic Modelling')
    def start = new Date()

    // -------------------
    // Get every inputs
    // -------------------

    int duration = input.getOrDefault("duration", 60) as Integer

    double timestep = input.getOrDefault("timestep", 1) as Double

    int gridStep = input.getOrDefault("gridStep", 10) as Integer

    int nIterations = (int) Math.round(duration/timestep)

    String method = "PROBA"
    if (input['method']) {
        method = input['method'] as String
    }
    double temperature = input.getOrDefault("confTemperature",20.0) as Double

    String sources_table_name = input['tableRoads']
    // do it case-insensitive
    sources_table_name = sources_table_name.toUpperCase()
    // Check if srid are in metric projection.
    int sridSources = GeometryTableUtilities.getSRID(connection, TableLocation.parse(sources_table_name))
    if (!DataBaseUtilities.isSridMetric(connection, sridSources)) throw new IllegalArgumentException("Error : Please use a metric projection for "+sources_table_name+".")
    if (sridSources == 0) throw new IllegalArgumentException("Error : The table "+sources_table_name+" does not have an associated SRID.")

    logger.info('Start  time : ' + TimeCategory.minus(new Date(), start))

    sql.execute("DROP TABLE IF EXISTS ROAD_POINTS" )
    sql.execute("CREATE TABLE ROAD_POINTS(ROAD_ID serial, THE_GEOM geometry, LV int, LV_SPD real, HV int, HV_SPD real) AS SELECT r.PK, ST_Tomultipoint(ST_Densify(the_geom, "+gridStep+")), r.LV_D, r.LV_SPD_D, r.HGV_D, r.HGV_SPD_D FROM  "+sources_table_name+" r WHERE NOT ST_IsEmpty(r.THE_GEOM) ;")

    sql.execute("drop table SOURCES_GEOM if exists;" +
            "create table SOURCES_GEOM as SELECT ST_UpdateZ(the_geom,0.05) the_geom,ROAD_ID, LV , LV_SPD , HV , HV_SPD from ST_Explode('ROAD_POINTS');" +
            "alter table SOURCES_GEOM add PK INT AUTO_INCREMENT  PRIMARY KEY;")
    sql.execute("DROP TABLE IF EXISTS ROAD_POINTS")


    if (method.equalsIgnoreCase("PROBA")){
        System.println("Create the random road traffic table over the number of iterations... ")

        // Q/v is a density of vehicles per metre, and each source point stands for SPACING metres of its road,
        // so a point carries on average density times SPACING vehicles
        sql.execute("drop table VEHICLES_PROBA IF EXISTS;" +
                "create table VEHICLES_PROBA AS SELECT s.*, n.SPACING * case when s.LV_SPD  < 20 then 0.001*s.LV/20 else 0.001*s.LV/s.LV_SPD end  LV_DENS_D, n.SPACING * case when s.HV_SPD  < 20 then 0.001*s.HV/20 else 0.001*s.HV/s.HV_SPD end HGV_DENS_D  FROM SOURCES_GEOM s, " +
                "(SELECT r.PK ROAD_ID, ST_Length(r.THE_GEOM) / c.N SPACING FROM " + sources_table_name + " r, (SELECT ROAD_ID, COUNT(*) N FROM SOURCES_GEOM GROUP BY ROAD_ID) c WHERE r.PK = c.ROAD_ID) n WHERE s.ROAD_ID = n.ROAD_ID ;" +
                "alter table VEHICLES_PROBA add LENGTH double as select ST_LENGTH(the_geom) ;" +
                "ALTER TABLE VEHICLES_PROBA ALTER COLUMN LV_DENS_D double;" +
                "ALTER TABLE VEHICLES_PROBA ALTER COLUMN HGV_DENS_D double;" )

        IndividualVehicleEmissionProcessData probabilisticProcessData = new IndividualVehicleEmissionProcessData()
        probabilisticProcessData.setTemperature(temperature)
        probabilisticProcessData.setDynamicEmissionTable("VEHICLES_PROBA", sql)


        // random number > Vehicle or not / Light of Heavy
        //
        sql.execute("drop table if exists SOURCES_EMISSION;")
        sql.execute("create table SOURCES_EMISSION(PERIOD varchar, IDSOURCE integer, HZ63 double precision, HZ125 double precision, HZ250 double precision, HZ500 double precision, HZ1000 double precision, HZ2000 double precision, HZ4000 double precision, HZ8000 double precision);")
        def qry = 'INSERT INTO SOURCES_EMISSION(PERIOD, IDSOURCE, HZ63, HZ125, HZ250, HZ500, HZ1000, HZ2000, HZ4000, HZ8000) VALUES (?,?,?,?,?,?,?,?,?,?);'

        int nCarsPos = probabilisticProcessData.getCarsPositions()
        k = 0
        for (int it = 1; it < nIterations; it++) {
            Map<Integer, double[]> sourceLev = new HashMap<>()
            for (int iCar = 1; iCar < nCarsPos; iCar++) {

                // get source SoundLevel
                if (!sourceLev.containsKey(iCar)) {
                    double[] carsLevel = probabilisticProcessData.getCarsLevel(iCar)

                    if (carsLevel.sum()!= 0) sourceLev.put(iCar, carsLevel)
                }
            }
            sql.withBatch(100, qry) { ps ->
                for (Map.Entry<Integer, double[]> s : sourceLev.entrySet()) {
                    double time = it*timestep
                    ps.addBatch(time as String, s.key as Integer,
                            s.value[0] as Double, s.value[1] as Double, s.value[2] as Double,
                            s.value[3] as Double, s.value[4] as Double, s.value[5] as Double,
                            s.value[6] as Double, s.value[7] as Double)

                }
            }
        }
    } else {

        sql.execute("DROP TABLE IF EXISTS SOURCES_EMISSION")
        sql.execute("CREATE TABLE SOURCES_EMISSION(PERIOD VARCHAR NOT NULL, IDSOURCE int not null, HZ63 real, HZ125 real, HZ250 real, HZ500 real, HZ1000 real, HZ2000 real, HZ4000 real, HZ8000 real)")

        String insert = "INSERT INTO SOURCES_EMISSION VALUES(?, ?, ?, ?, ?, ?, ?, ?, ?, ?)"

        // the source points of each road are fetched by ROAD_ID below
        sql.execute("CREATE INDEX ON SOURCES_GEOM(ROAD_ID)")

        int roadCount = JDBCUtilities.getRowCount(connection, sources_table_name)

        // group the inserts in batches instead of one INSERT statement per emitting point,
        // keeping autocommit on: on H2 one large transaction is slower than autocommit batches
        PreparedStatement batchInsert = connection.prepareStatement(insert)
        int pendingInserts = 0

        sql.query("SELECT * FROM    " + sources_table_name + "   ;    ", { ResultSet result ->

            SpatialResultSet rs = result.unwrap(SpatialResultSet.class)
            int k = 1

            while (rs.next()) {
                Road road = new Road()
                if (k % 100 == 0 || k == roadCount) {
                    logger.info(k + "/" + roadCount + "    % " + 100 * k / roadCount)
                }
                k++

                road.setRoad(
                        rs.getLong('PK'),
                        "",
                        rs.getGeometry('THE_GEOM'),
                        rs.getInt('LV_D'),
                        rs.getDouble('LV_SPD_D'),
                        rs.getInt('HGV_D'),
                        rs.getDouble('HGV_SPD_D')
                )
                road.setTemperature(temperature)

                sql.query("SELECT * FROM SOURCES_GEOM WHERE ROAD_ID = " + road.id, { ResultSet result2 ->
                    SpatialResultSet rs2 = result2.unwrap(SpatialResultSet.class)
                    while (rs2.next()) {
                        road.source_points.add(new SourcePoint(
                                rs2.getLong('PK'),
                                rs2.getGeometry('THE_GEOM')
                        ))
                    }
                })


                for (double time = 0; time < duration; time += timestep) {
                    road.move(time, duration)

                    for (SourcePoint source in road.source_points) {
                        if (source.levels[0]> 0.0){
                            batchInsert.setDouble(1, time)
                            batchInsert.setLong(2, source.id)
                            for (int freq = 0; freq < 8; freq++) {
                                batchInsert.setDouble(3 + freq, source.levels[freq])
                            }
                            batchInsert.addBatch()
                            if (++pendingInserts >= 500) {
                                batchInsert.executeBatch()
                                pendingInserts = 0
                            }
                        }
                    }

                }
            }
        })
        if (pendingInserts > 0) {
            batchInsert.executeBatch()
        }
        batchInsert.close()
    }
    // IDSOURCE must be the leading column: both the per-cell emission fetch and the
    // Noise_From_Attenuation_Matrix join look rows up by IDSOURCE (H2 nested-loop joins
    // cannot use an index whose leading column is PERIOD for those lookups)
    sql.execute("CREATE INDEX ON SOURCES_EMISSION(IDSOURCE, PERIOD)")
    sql.execute("drop table VEHICLES_PROBA if exists;")


    logger.info('Intermediate  time : ' + TimeCategory.minus(new Date(), start))
    logger.info("Export data to table")


    resultString = "Calculation Done ! The table SOURCES_EMISSION and SOURCES_GEOM has been created."

    // print to command window
    logger.info('Result : ' + resultString)
    logger.info('End : Traffic Probabilistic Modelling')
    logger.info('Duration : ' + TimeCategory.minus(new Date(), start))

    return [result : "SOURCES_GEOM"]
}



/**
 *
 */
class Road {

    long id
    String type
    LineString geom
    int lv
    double lv_spd
    int hv
    double hv_spd
    double length

    public List<SourcePoint> source_points = new ArrayList<SourcePoint>()

    List<LineSegment> line_segments = new ArrayList<LineSegment>()

    List<Vehicle> vehicles = new ArrayList<Vehicle>()

    Map<String, LwCorrectionGenerator> lw_corr_generators = new LinkedHashMap<>()

    int seed = 2528432

    Road(){
        line_segments.clear()
        vehicles.clear()
        lw_corr_generators.clear()
        source_points.clear()
    }

    void setRoad(long id, String type, Geometry geom, int lv, double lv_spd, int hv, double hv_spd) {
        if (geom.getGeometryType() == "MultiLineString") {
            geom = geom.getGeometryN(0)
        }
        if (geom.getGeometryType() != "LineString") {
            throw new InvalidParameterException("Only LineString Geometry is supported")
        }
        this.id = id
        this.type = type
        this.geom = (LineString) geom
        this.lv = lv
        this.lv_spd = lv_spd
        this.hv = hv
        this.hv_spd = hv_spd
        this.length = geom.getLength()

        Coordinate[] coordinates = geom.getCoordinates()
        for(int i = 1; i < coordinates.length; i++){
            line_segments.add(new LineSegment(coordinates[i-1], coordinates[i]))
        }

        /*for (String vehicle_type: [
                Vehicle.LIGHT_VEHICLE_TYPE, Vehicle.MEDIUM_VEHICLE_TYPE, Vehicle.HEAVY_VEHICLE_TYPE,
                Vehicle.MOPEDS_VEHICLE_TYPE, Vehicle.MOTORCYCLE_VEHICLE_TYPE
        ]) {
            lw_corr_generators.put(vehicle_type, new LwCorrectionGenerator(vehicle_type, 1.0, "meanEn"))
        }*/

        double start
        DisplacedNegativeExponentialDistribution distribution = new DisplacedNegativeExponentialDistribution(lv, 1, seed)
        start = 0
        def samples = distribution.getSamples(lv)
        for (int i = 0; i < lv; i++) {
            start += samples[i]
            vehicles.add(new Vehicle(lv_spd / 3.6, length, start, Vehicle.LIGHT_VEHICLE_TYPE, (i % 2 == 1), 0))
        }
        distribution = new DisplacedNegativeExponentialDistribution(hv, 1, seed)
        start = 0
        samples = distribution.getSamples(hv)
        for (int i = 0; i < hv; i++) {
            start += samples[i]
            vehicles.add(new Vehicle(hv_spd / 3.6, length, start, Vehicle.HEAVY_VEHICLE_TYPE, (i % 2 == 1), 0))
        }
        for (Vehicle vehicle: vehicles) {
            vehicle.lw_correction = 2 //lw_corr_generators.get(vehicle.vehicle_type).generate()
        }
    }

    void setTemperature(double temperature) {
        for (Vehicle vehicle : vehicles) {
            vehicle.temperature = temperature
        }
    }

    void move(double time, double max_time) {
        resetSourceLevels()
        for (Vehicle vehicle in vehicles) {
            vehicle.move(time, max_time)
            if (vehicle.exists) {
                updateSourceLevels(vehicle)
            }
        }
    }

    void updateSourceLevels(Vehicle vehicle) {
        SourcePoint closest = null
        SourcePoint secondary_closest = null
        Coordinate vehicle_point = getPoint(vehicle.getPosition())
        double distance = -1
        double secondary_distance = -1
        for (SourcePoint source in source_points) {
            double dist = vehicle_point.distance(source.geom.getCoordinate())
            if (distance == -1) {
                closest = source
                distance = dist
                continue
            }
            if (dist < distance) {
                secondary_closest = closest
                secondary_distance = distance
                closest = source
                distance = dist
                continue
            }
            if (dist < secondary_distance) {
                secondary_closest = source
                secondary_distance = dist
            }
        }
        double[] vehicle_levels = vehicle.getLw()
        double primary_weight = 1.0
        double secondary_weight = 0.0
        if (secondary_closest != null) {
            primary_weight = 1 - distance / (distance + secondary_distance)
            secondary_weight = 1 - secondary_distance / (distance + secondary_distance)
        }
        for (int freq = 0; freq < closest.levels.length; freq++) {
            closest.levels[freq] = 10 * Math.log10(Math.pow(10, closest.levels[freq] / 10) + primary_weight * Math.pow(10, vehicle_levels[freq] / 10))
            if (secondary_closest != null) {
                secondary_closest.levels[freq] = 10 * Math.log10(Math.pow(10, secondary_closest.levels[freq] / 10) + secondary_weight * Math.pow(10, vehicle_levels[freq] / 10))
            }
        }
    }

    void resetSourceLevels() {
        for (SourcePoint source in source_points) {
            for (int freq = 0; freq < source.levels.length; freq++) {
                source.levels[freq] = -99.0
            }
        }
    }

    Coordinate getPoint(double position) {
        double vh_pos = position % length
        vh_pos = (vh_pos + length) % length // handle negative positions (backward vehicles)
        double accum_length = 0.0
        Coordinate result = null
        for (LineSegment line in line_segments) {
            if ((line.getLength() + accum_length) < vh_pos) {
                accum_length += line.getLength()
                continue
            }
            double vh_pos_fraction = (vh_pos - accum_length) / line.getLength()
            result = line.pointAlong(vh_pos_fraction)
            break
        }
        return result
    }

    int getCode() {
        if (!type_codes.containsKey(type)) {
            return 0
        }
        return type_codes.get(type).toInteger()
    }


}


class SourcePoint {
    long id
    Point geom
    int[] freqs = [63, 125, 250, 500, 1000, 2000, 4000, 8000];
    double[] levels = new double[freqs.length];

    SourcePoint(long id, Geometry geom) {
        if (geom.getGeometryType() != "Point") {
            throw new InvalidParameterException("Only Point Geometry is supported")
        }
        this.id = id
        this.geom = (Point) geom
    }
}

class Vehicle {

    final static String LIGHT_VEHICLE_TYPE = "1"
    final static String MEDIUM_VEHICLE_TYPE = "2"
    final static String HEAVY_VEHICLE_TYPE = "3"
    final static String MOPEDS_VEHICLE_TYPE = "4"
    final static String MOTORCYCLE_VEHICLE_TYPE = "4"

    static int last_id = 0

    static do_loop = false
    static Random rand = new Random(681254665)

    String vehicle_type = LIGHT_VEHICLE_TYPE
    int id = 0
    double position = 0.0
    double max_position = 0.0
    double speed = 0.0 // m/s
    double time_offset = 10.0 // shift everything by X seconds to ensure enough traffic exists
    double time = 0.0
    double start_time = 0
    boolean exists = false
    boolean backward = false

    double lw_correction = 0.0
    double temperature = 20

    static int getNextId() {
        last_id++
        return last_id
    }

    Vehicle(double speed, double length, double start, String type, boolean is_back, int road_type) {
        max_position = length
        vehicle_type = type
        start_time = start
        backward = is_back
        id = getNextId()

        if (road_type == 0 ) {
            this.speed = (3 * speed / 4) + (rand.nextGaussian() + 1) * (speed / 4)
        }
        if (this.vehicle_type == HEAVY_VEHICLE_TYPE || this.vehicle_type == MEDIUM_VEHICLE_TYPE) {
            this.speed = Math.min(this.speed, 90 / 3.6) // max 90km/h for heavy vehicles
        }
    }

    Vehicle(double speed, double length, double start) {
        this(speed, length, start, LIGHT_VEHICLE_TYPE, false, 5113)
    }

    Vehicle(double speed, double length) {
        this(speed, length, 0.0, LIGHT_VEHICLE_TYPE, false, 5113)
    }

    void move(double input_time, double max_time) {
        time = (input_time + time_offset) % max_time
        double real_speed = (backward ? (-1 * speed) : speed)
        if (do_loop) {
            exists = true
            position = ((time + max_time + start_time) % max_time) * real_speed
        }
        else {
            if (time >= start_time) {
                exists = true
                position = ((time - start_time) % max_time) * real_speed
            } else {
                exists = false
            }
            if (position > max_position || position < -max_position) {
                exists = false
            }
        }
    }

    double getPosition() {
        return position % max_position;
    }

    double[] getLw() {
        int[] freqs = [63, 125, 250, 500, 1000, 2000, 4000, 8000];
        double[] result = new double[freqs.length];
        if (!exists) {
            for (int i = 0; i < freqs.length; i++) {
                result[i] = -99.0;
            }
            return result;
        }
        for (int i = 0; i < freqs.length; i++) {

            RoadVehicleCnossosvarParameters rsParametersDynamic = new RoadVehicleCnossosvarParameters(
                    speed * 3.6, 0, vehicle_type, 0,  true, 1, id      )
            rsParametersDynamic.setRoadSurface("REF")
            rsParametersDynamic.setTemperature(temperature)
            rsParametersDynamic.setFrequency(freqs[i])
            // remove lw_correction
            result[i] = RoadVehicleCnossosvar.evaluate(rsParametersDynamic) + lw_correction;
        }
        return result;
    }
}


class LwCorrectionGenerator {

    static Random rand = new Random(546656812)


    final private static LinkedHashMap<String, List<Double> > distributions = [
            (Vehicle.LIGHT_VEHICLE_TYPE) : [0],
            (Vehicle.MEDIUM_VEHICLE_TYPE) : [0],
            (Vehicle.HEAVY_VEHICLE_TYPE) : [0],
            (Vehicle.MOPEDS_VEHICLE_TYPE) : [0],
            (Vehicle.MOTORCYCLE_VEHICLE_TYPE) : [0]
    ];

    List<Double> xy_values;
    List<Double> partition;
    double dx = 1.0


    LwCorrectionGenerator(String type, double dx, String zero_point) {
        List<Double> values = new ArrayList<Double>(distributions.get(type))
        int n = values.size()
        this.dx = dx
        List<Double> cum_dist = cumDist(values)
        partition = new ArrayList<Double>(cum_dist)
        partition.remove(n-1)
        xy_values = new ArrayList<Double>()
        double median = 0
        double meandB = 0
        double meanEn = 0
        for (double i = 0; i < n; i +=dx) {
            xy_values.add(i)
            if (median <= 0 && cum_dist[(int) i] >= 50) {
                median = i
            }
        }
        List<Double> xy_values_en = new ArrayList<Double>()
        for (int i = 0; i < xy_values.size(); i++) {
            xy_values_en.add(Math.pow(10, xy_values[i] / 10))
        }
        meandB = multiplyAndSum(values, xy_values) / sum(values)
        meanEn = 10 * Math.log10(multiplyAndSum(values, xy_values_en) / sum(values))
        if (zero_point == "median") {
            xy_values = xy_values.stream().map({ e -> e - median}).collect(Collectors.toList())
        }
        else if (zero_point == "meandB") {
            xy_values = xy_values.stream().map({ e -> e - meandB}).collect(Collectors.toList())
        }
        else {
            xy_values = xy_values.stream().map({ e -> e - meanEn}).collect(Collectors.toList())
        }
    }

    double generate() {
        def result = xy_values[rouletteRand(partition)]
        result += uniRand(-dx/2.0,dx/2.0)
        return result
    }

    static List<Double> cumDist(List<Double> array) {
        List<Double> input = new ArrayList<Double>(array)
        double divide = sum(input)
        input = input.stream().map({ e -> e / divide }).collect(Collectors.toList())
        List<Double> out = new ArrayList<Double>()
        out.add(input[0])
        for (int i = 1; i < input.size(); i++)
            out.add(out.last() + input[i])
        out = out.stream().map({ e -> e * 100.0}).collect(Collectors.toList())
        return out
    }
    static double sum(List<Double> list) {
        double sum = 0;
        for (double i : list)
            sum = sum + i;
        return sum;
    }
    static double multiplyAndSum(List<Double> list1, List<Double> list2) {
        int max = Math.min(list1.size(), list2.size());
        double sum = 0;
        for (int i = 0; i < max; i++) {
            sum += list1[i] * list2[i];
        }
        return sum;
    }

    static double uniRand(double left, double right) {
        return left + rand.nextDouble() * (right - left)
    }
    static double rouletteRand(List<Double> partition) {
        double r = rand.nextDouble() * 100.0
        double v = 0
        for (i in 0..<partition.size()) {
            if (r > partition[i]) {
                v = i + 1
            }
        }
        return v
    }

}


abstract class HeadwayDistribution {

    protected static int seed;
    Random random;

    HeadwayDistribution(int seed) {
        this.seed = seed;
        random = new Random(seed);
    }

    HeadwayDistribution() {
        this(1234)
    }

    abstract double inverseCumulativeProbability(double p);

    double getNext() {
        return inverseCumulativeProbability(random.nextDouble())
    }

    double[] getSamples(int n) {
        double[] result = new double[n];
        for (i in 0..<n) {
            result[i] = getNext()
        }
        return result
    }
}

// De Coensel, B.; Brown, A.L.; Tomerini, D. A road traffic noise pattern simulation model that includes distributions of vehicle sound power levels. Appl. Acoust. 2016, 111, 170–178.
class DisplacedNegativeExponentialDistribution extends HeadwayDistribution {

    int hmin
    double q; // number of vehicles per second !
    double lambda;

    DisplacedNegativeExponentialDistribution(int rate, int hmin) { // rate = veh/hour
        this(rate, hmin, seed)
    }
    DisplacedNegativeExponentialDistribution(int rate, int hmin, int seed) { // rate = veh/hour
        super(seed);
        this.q = rate / 3600
        this.hmin = hmin
        this.lambda = q / (1.0 - q * hmin)
    }

    @Override
    double inverseCumulativeProbability(double p) {
        // cumulative probability: p = 1 - exp[-lambda*(t-hmin)]
        return hmin - Math.log(1.0 - p) / lambda
    }
}

/**
 *
 */
class IndividualVehicleEmissionProcessData {

    double temperature = 20

    Map<Integer, Double> SPEED_LV = new HashMap<>()
    Map<Integer, Double> SPEED_HV = new HashMap<>()
    Map<Integer, Double> LV = new HashMap<>()
    Map<Integer, Double> HV = new HashMap<>()
    Map<Integer, Double> LV_WEIGHT = new HashMap<>()
    Map<Integer, Double> HV_WEIGHT = new HashMap<>()
    // The spectra only depend on the source speeds, so the possible outputs of
    // getCarsLevel are computed once per source instead of once per source and time step
    Map<Integer, double[]> LEVEL_LV_ONLY = new HashMap<>()
    Map<Integer, double[]> LEVEL_HV_ONLY = new HashMap<>()
    Map<Integer, double[]> LEVEL_LV_AND_HV = new HashMap<>()
    final double[] LEVEL_NO_VEHICLE = new double[8]
    int nCars = 0

    double[] getCarsLevel(int idSource) throws SQLException {
        boolean lvPresent = Math.random() < LV.get(idSource)
        boolean hvPresent = Math.random() < HV.get(idSource)
        if (lvPresent && hvPresent) {
            return LEVEL_LV_AND_HV.get(idSource)
        } else if (lvPresent) {
            return LEVEL_LV_ONLY.get(idSource)
        } else if (hvPresent) {
            return LEVEL_HV_ONLY.get(idSource)
        }
        return LEVEL_NO_VEHICLE
    }

    double[] vehicleSpectrum(double speed, String veh_type) {
        def list = [63, 125, 250, 500, 1000, 2000, 4000, 8000]
        double[] result = new double[list.size()]
        int kk = 0
        for (f in list) {
            int acc = 0
            String RoadSurface = "REF"
            boolean Stud = false
            int acc_type = 1
            double LwStd = 1
            int VehId = 10

            RoadVehicleCnossosvarParameters rsParameters = new RoadVehicleCnossosvarParameters(speed, acc, veh_type, acc_type, Stud, LwStd, VehId)
            rsParameters.setTemperature(temperature)
            rsParameters.setRoadSurface(RoadSurface)
            rsParameters.setSlopePercentage(0)
            rsParameters.setFrequency(f)

            result[kk] = RoadVehicleCnossosvar.evaluate(rsParameters)
            kk++
        }
        return result
    }

    static double[] combineSpectrums(double[] res_LV, double[] res_HV) {
        double[] res_d = new double[res_LV.length]
        for (int kk = 0; kk < res_d.length; kk++) {
            res_d[kk] = 10 * Math.log10(Math.pow(10, res_LV[kk] / 10) + Math.pow(10, res_HV[kk] / 10))
        }
        return res_d
    }

    static double[] addLevel(double[] spectrum, double dB) {
        for (int kk = 0; kk < spectrum.length; kk++) {
            spectrum[kk] += dB
        }
        return spectrum
    }

    int getCarsPositions(){
        nCars = SPEED_LV.size()
        return nCars
    }
    void setTemperature(double temperature) {
        this.temperature = temperature
    }

    void setDynamicEmissionTable(String tablename, Sql sql) {
        //////////////////////
        // Import file text
        //////////////////////

        // Remplissage des variables avec le contenu du fichier plan d'exp
        sql.eachRow('SELECT PK,  LV_SPD, LV_DENS_D,  HV_SPD, HGV_DENS_D FROM ' + tablename + ';') { row ->
            int pk = (int) row[0]
            SPEED_LV.put(pk, (double) row[1])
            // a mean count above 1 cannot be a presence probability, so the point is always
            // occupied and its vehicle emits the energy of the whole count
            LV.put(pk, Math.min(1d, (double) row[2]))
            LV_WEIGHT.put(pk, Math.max(1d, (double) row[2]))
            SPEED_HV.put(pk, (double) row[3])
            HV.put(pk, Math.min(1d, (double) row[4]))
            HV_WEIGHT.put(pk, Math.max(1d, (double) row[4]))
        }
        for (Integer pk : SPEED_LV.keySet()) {
            double[] lv = addLevel(vehicleSpectrum(SPEED_LV.get(pk), "1"), 10 * Math.log10(LV_WEIGHT.get(pk)))
            double[] hv = addLevel(vehicleSpectrum(SPEED_HV.get(pk), "3"), 10 * Math.log10(HV_WEIGHT.get(pk)))
            LEVEL_LV_ONLY.put(pk, lv)
            LEVEL_HV_ONLY.put(pk, hv)
            LEVEL_LV_AND_HV.put(pk, combineSpectrums(lv, hv))
        }
    }
}