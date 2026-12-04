/**
 * NoiseModelling is a library capable of producing noise maps. It can be freely used either for research and education, as well as by experts in a professional use.
 * <p>
 * NoiseModelling is distributed under GPL 3 license. You can read a copy of this License in the file LICENCE provided with this software.
 * <p>
 * Official webpage : http://noise-planet.org/noisemodelling.html
 * Contact: contact@noise-planet.org
 */
package org.noise_planet.noisemodelling.propagation;

import org.h2gis.utilities.JDBCUtilities;
import org.noise_planet.noisemodelling.pathfinder.profilebuilder.ProfileBuilder;
import org.noise_planet.noisemodelling.pathfinder.utils.AcousticIndicatorsFunctions;
import org.noise_planet.noisemodelling.propagation.cnossos.CnossosAttenuationParameters;

import java.sql.*;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Input parameters for the propagation model
 * @author Pierre Aumond
 * @author Judicaël Picaut, UMRAE
 * @author Martin Glesser
 */
public class AttenuationParameters {
    /** Thermodynamic constants */
    public static final double K_0 = 273.15; // Absolute zero in Celsius
    public static final double Pref = 101325; // Standard atmosphere atm (Pa)
    public static final double Kref = 293.15;	// Reference ambient atmospheric temperature (K)
    /** Temperature in Celsius */
    public double temperature = 15;
    /**
     * Represents the relative humidity in percentage, ranging from 0 to 100.
     * This variable is utilized in various calculations related to atmospheric
     * attenuation and sound propagation.
     */
    public double humidity = 70;
    /**
     * Standard atmosphere atm (Pa)
     */
    public double pressure = Pref;
    public double[] alpha_atmo; // Atmospheric absorption coefficient (dB/km)
    /** Frequency bands values, by third octave */
    protected List<Integer> freq_lvl;
    protected List<Double> freq_lvl_exact;
    protected List<Double> freq_lvl_a_weighting;
    /**
     * Represents the default speed of sound in air under standard conditions, measured in meters per second.
     * The value is typically used as a constant for computations requiring the speed of sound.
     * Standard conditions assume a temperature of 15°C at sea level atmospheric pressure.
     */
    public double celerity = 340;

    public AttenuationParameters() {
        this(false);
    }

    public AttenuationParameters(boolean thirdOctave) {
        if(!thirdOctave) {
            // Default frequencies are in octave bands
            freq_lvl = Arrays.asList(AcousticIndicatorsFunctions.asOctaveBands(ProfileBuilder.DEFAULT_FREQUENCIES_THIRD_OCTAVE));
            freq_lvl_exact = Arrays.asList(AcousticIndicatorsFunctions.asOctaveBands(ProfileBuilder.DEFAULT_FREQUENCIES_EXACT_THIRD_OCTAVE));
            freq_lvl_a_weighting = Arrays.asList(AcousticIndicatorsFunctions.asOctaveBands(ProfileBuilder.DEFAULT_FREQUENCIES_A_WEIGHTING_THIRD_OCTAVE));
        } else {
            // third octave bands
            freq_lvl = Arrays.stream(ProfileBuilder.DEFAULT_FREQUENCIES_THIRD_OCTAVE).boxed().collect(Collectors.toList());
            freq_lvl_exact = Arrays.asList(ProfileBuilder.DEFAULT_FREQUENCIES_EXACT_THIRD_OCTAVE);
            freq_lvl_a_weighting = Arrays.asList(ProfileBuilder.DEFAULT_FREQUENCIES_A_WEIGHTING_THIRD_OCTAVE);
        }
        init();
    }

    /**
     * Copy constructor
     */
    public AttenuationParameters(AttenuationParameters other) {
        this.humidity = other.humidity;
        this.pressure = other.pressure;
        this.alpha_atmo = other.alpha_atmo;
        this.freq_lvl = other.freq_lvl;
        this.freq_lvl_exact = other.freq_lvl_exact;
        this.freq_lvl_a_weighting = other.freq_lvl_a_weighting;
        this.temperature = other.temperature;
        this.celerity = other.celerity;
    }

    protected void init() {
        this.setTemperature(temperature);
    }

    /**
     * @param temperature Temperature in ° Celsius
     */
    public AttenuationParameters setTemperature(double temperature) {
        this.temperature = temperature;
        this.celerity = computeCelerity(temperature + K_0);
        this.alpha_atmo = getAtmoCoeffArray(freq_lvl_exact,  temperature,  pressure,  humidity);
        return this;
    }

    /**
     * Compute sound celerity in air ISO 9613-1:1993(F)
     * @param k Temperature in kelvin
     * @return Sound celerity in m/s
     */
    public static double computeCelerity(double k) {
        return 343.2 * Math.sqrt(k/Kref);
    }

    /**
     * get the atmospheric attenuation coefficient in dB/km at the nominal center frequency for each frequency band, in accordance with ISO 9613-1.
     * @return alpha_atmo
     */
    public double[] getAlpha_atmo() {
        return alpha_atmo;
    }

    /**
     * Compute the atmospheric absorption coefficient array (dB/km)
     *
     * @param freq_lvl acoustic frequency array (Hz)
     * @param temperature Temperative in °Celsius
     * @param pressure atmospheric pressure (in Pa)
     * @param humidity relative humidity (in %) (0-100)
     * @return atmospheric absorption coefficient array (dB/km)
     */
    public static double[] getAtmoCoeffArray(List<Double> freq_lvl, double temperature, double pressure, double humidity){
        double[] alpha_atmo;
        // Compute atmospheric alpha value by specified frequency band
        alpha_atmo = new double[freq_lvl.size()];
        for (int idfreq = 0; idfreq < freq_lvl.size(); idfreq++) {
            alpha_atmo[idfreq] = getAlpha(freq_lvl.get(idfreq), temperature, pressure, humidity);
        }
        return alpha_atmo;
    }

    /**
     * Compute the atmospheric absorption coefficient (dB/km) according to ISO-9613 p1
     *
     * @param frequency acoustic frequency (Hz)
     * @param temperature Temperative in °Celsius
     * @param pressure atmospheric pressure (in Pa)
     * @param humidity relative humidity (in %) (0-100)
     * @return Attenuation coefficient dB/KM
     */
    public static double getAlpha(double frequency, double temperature, double pressure, double humidity) {
        return getCoefAttAtmos(frequency, humidity, pressure, temperature + K_0);
    }

    /**
     * Compute the atmospheric absorption coefficient (dB/km) according to ISO-9613 p1
     *
     * @param frequency Frequency (Hz)
     * @param humidity Humidity %
     * @param pressure Pressure in pascal
     * @param T_kel Temperature in kelvin
     * @return Atmospheric absorption dB/km
     */
    public static double getCoefAttAtmos(double frequency, double humidity, double pressure, double T_kel) {

        final double Kelvin = 273.15;	//For converting to Kelvin
        final double e = 2.718282;

        double T_ref = Kelvin + 20;     //Reference temp = 20 degC
        double T_rel = T_kel / T_ref;   //Relative temp
        double T_01 = Kelvin + 0.01;    //Triple point isotherm temperature (Kelvin)
        double P_ref = 101.325;         //Reference atmospheric P = 101.325 kPa
        double P_rel = (pressure / 1e3) / P_ref;       //Relative pressure

        //Get Molecular Concentration of water vapor
        double P_sat_over_P_ref = Math.pow(10,((-6.8346 * Math.pow((T_01 / T_kel), 1.261)) + 4.6151));
        double H = humidity * (P_sat_over_P_ref/P_rel); 		// h from ISO 9613-1, Annex B, B.1

        //fro from ISO 9613-1, 6.2, eq.3
        double Fro = P_rel * (24 + 40400 * H * (0.02 + H) / (0.391 + H));

        //frn from ISO 9613-1, 6.2, eq.4
        double Frn = P_rel / Math.sqrt(T_rel) * (9 + 280 * H * Math.pow(e,(-4.17 * (Math.pow(T_rel,(-1.0/3.0)) - 1))));

        //xc, xo and xn from ISO 9613-1, 6.2, part of eq.5
        double Xc = 0.0000000000184 / P_rel * Math.sqrt(T_rel);
        double Xo = 0.01275 * Math.pow(e,(-2239.1 / T_kel)) * Math.pow((Fro + (frequency*frequency / Fro)), -1);
        double Xn = 0.1068 * Math.pow(e,(-3352.0 / T_kel)) * Math.pow((Frn + (frequency*frequency / Frn)), -1);

        //alpha from ISO 9613-1, 6.2, eq.5
        double Alpha = 20 * Math.log10(e) * frequency * frequency * (Xc + Math.pow(T_rel,(-5.0/2.0)) * (Xo + Xn));

        return Alpha * 1000;
    }

    public List<Integer> getFrequencies() {
        return freq_lvl;
    }

    public void setFrequencies(List<Integer> freq_lvl) {
        this.freq_lvl = freq_lvl;
        freq_lvl_exact = new ArrayList<>();
        freq_lvl_a_weighting = new ArrayList<>();
        ProfileBuilder.initializeFrequencyArrayFromReference(freq_lvl, freq_lvl_exact, freq_lvl_a_weighting);
        init();
    }

    /**
     * @param freq_lvl Frequency values for column names
     * @param freq_lvl_exact Exact frequency values for computations
     * @param freq_lvl_a_weighting A weighting values
     */
    public void setFrequencies(List<Integer> freq_lvl, List<Double> freq_lvl_exact,
                                 List<Double> freq_lvl_a_weighting) {
        this.freq_lvl = Collections.unmodifiableList(freq_lvl);
        this.freq_lvl_exact = Collections.unmodifiableList(freq_lvl_exact);
        this.freq_lvl_a_weighting = Collections.unmodifiableList(freq_lvl_a_weighting);
        init();
    }

    public double getHumidity() {
        return humidity;
    }

    /**
     * Set relative humidity in percentage.
     * @param humidity relative humidity in percentage. 0-100
     */
    public AttenuationParameters setHumidity(double humidity) {
        this.humidity = humidity;
        this.alpha_atmo = getAtmoCoeffArray(freq_lvl_exact,  temperature,  pressure,  humidity);
        return this;
    }

    public double getTemperature() {
        return temperature;
    }

    public double getCelerity() {
        return celerity;
    }

    /**
     * Writes the attenuation parameters to an H2 database table. If the specified table does not exist,
     * it will create the table. Then it inserts or merges the data into the table for the given period.
     * This method must be overridden in child classes if you want to write parameters that are specific
     * to one particular propagation model (see CnossosAttenuationParameters for instance).
     *
     * @param connection the database connection to the H2 instance
     * @param tableName the name of the table in the database
     * @param period the time period for which the parameters are being saved
     * @throws SQLException if a database access error occurs
     */
    public void writeToDatabase(Connection connection, String tableName, String period) throws SQLException {
        String createTableSQL = "CREATE TABLE IF NOT EXISTS " + tableName + " (" +
                "PERIOD VARCHAR PRIMARY KEY," +
                "PRESSURE REAL," +
                "HUMIDITY REAL," +
                "TEMPERATURE REAL)";

        try (var stmt = connection.createStatement()) {
            stmt.execute(createTableSQL);
        }

        String insertSQL = "INSERT INTO " + tableName +
                " (PERIOD, PRESSURE, HUMIDITY, TEMPERATURE) " +
                "VALUES (?, ?, ?, ?)";

        try (var pstmt = connection.prepareStatement(insertSQL)) {
            pstmt.setString(1, period);
            pstmt.setDouble(2, pressure);
            pstmt.setDouble(3, humidity);
            pstmt.setDouble(4, getTemperature());
            pstmt.executeUpdate();
        }
    }

    /**
     * Reads attenuation parameters from a database ResultSet and populates a map
     * with these parameters for different periods.
     *
     * @param rs the ResultSet object containing the query results with attenuation parameters
     * @param cnossosParametersPerPeriod a map to store the attenuation parameters
     *                                   indexed by the corresponding period
     * @throws SQLException if a database access error occurs or if the wind rose array
     *                      length does not match the expected default length
     */
    public static void readFromDatabase(ResultSet rs, Map<String, AttenuationParameters> cnossosParametersPerPeriod) throws SQLException {
        CnossosAttenuationParameters params = new CnossosAttenuationParameters();
        ResultSetMetaData metaData = rs.getMetaData();
        int occurrenceColumnIndex = JDBCUtilities.getFieldIndex(metaData, "WINDROSE");
        if(rs.getMetaData().getColumnType(occurrenceColumnIndex) == Types.ARRAY) {
            // Old format of probability occurrence
            Array occurrence = rs.getArray("WINDROSE");
            params.windRose = new DiscreteFavourableProbability(convertSqlArrayToDoubleArray(occurrence));
        } else {
            // Named favourable probability or string encoded array
            String occurrence = rs.getString("WINDROSE").trim();
            parseFavourableProbabilityString(occurrence, params);
        }
        params.pressure = rs.getDouble("PRESSURE");
        params.humidity = rs.getDouble("HUMIDITY");
        params.gDisc = rs.getBoolean("GDISC");
        params.prime2520 = rs.getBoolean("PRIME2520");
        // Use the method as it will initialize the other parameters
        params.setTemperature(rs.getDouble("TEMPERATURE"));
        cnossosParametersPerPeriod.put(rs.getString("PERIOD"), params);
    }
}
