package org.noise_planet.noisemodelling.propagation.cnossos;

import org.h2gis.utilities.JDBCUtilities;
import org.noise_planet.noisemodelling.propagation.AttenuationParameters;

import java.sql.*;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Input parameters for the CNOSSOS EU propagation model
 * @author Pierre Aumond
 * @author Judicaël Picaut, UMRAE
 */
public class CnossosAttenuationParameters extends AttenuationParameters {
    // Thermodynamic constants
    public static final  double Kref = 293.15;	// Reference ambient atmospheric temperature (K)
    public static final  double FmolO = 0.209;	// Mole fraction of oxygen
    public static final  double FmolN = 0.781;	// Mole fraction of nitrogen
    public static final  double KvibO = 2239.1;// Vibrational temperature of oxygen (K)
    public static final  double KvibN = 3352.0;// Vibrational temperature of the nitrogen (K)
    public static final  double K01 = 273.16;  // Isothermal temperature at the triple point (K)
    public static final double a8 = (2 * Math.PI / 35.0) * 10 * Math.log10(Math.pow(Math.exp(1),2));

    /** Frequency power terms of the ground effect equation (2.5.15), one value per frequency band.
     * Those terms are precalculated to speed up the computation.
     * */
    public double[] groundFm25;
    public double[] groundFm15;
    public double[] groundFm075;
    public double defaultOccurrence = 0.5;

    public boolean gDisc = true;     // choose between accept G discontinuity or not
    public boolean prime2520 = false; // choose to use prime values to compute eq. 2.5.20
    /** probability occurrence favourable condition */
    public FavourableProbability windRose  = new DiscreteFavourableProbability();

    public CnossosAttenuationParameters() {
        this(false);
    }

    public CnossosAttenuationParameters(boolean thirdOctave) {
        super(thirdOctave);
        init();
    }

    /**
     * Copy constructor
     */
    public CnossosAttenuationParameters(CnossosAttenuationParameters other) {
        super(other);
        this.groundFm25 = other.groundFm25;
        this.groundFm15 = other.groundFm15;
        this.groundFm075 = other.groundFm075;
        this.defaultOccurrence = other.defaultOccurrence;
        this.gDisc = other.gDisc;
        this.prime2520 = other.prime2520;
        this.windRose = other.windRose;
    }

    /**
     * @param freq_lvl Frequency values for column names
     * @param freq_lvl_exact Exact frequency values for computations
     * @param freq_lvl_a_weighting A weighting values
     */
    public CnossosAttenuationParameters(List<Integer> freq_lvl, List<Double> freq_lvl_exact,
                                 List<Double> freq_lvl_a_weighting) {
        this.freq_lvl = Collections.unmodifiableList(freq_lvl);
        this.freq_lvl_exact = Collections.unmodifiableList(freq_lvl_exact);
        this.freq_lvl_a_weighting = Collections.unmodifiableList(freq_lvl_a_weighting);
        init();
    }

    @Override
    protected void init() {
        groundFm25 = new double[freq_lvl.size()];
        groundFm15 = new double[freq_lvl.size()];
        groundFm075 = new double[freq_lvl.size()];
        for (int idFreq = 0; idFreq < freq_lvl.size(); idFreq++) {
            int fm = freq_lvl.get(idFreq);
            groundFm25[idFreq] = Math.pow(fm, 2.5);
            groundFm15[idFreq] = Math.pow(fm, 1.5);
            groundFm075[idFreq] = Math.pow(fm, 0.75);
        }
        super.init();
    }

    /**
     * Returns the wind rose for favourable probability calculations.
     * @return the favourable probability interface
     */
    public FavourableProbability getWindRose() {
        return windRose;
    }

    /**
     * Sets the wind rose for favourable probability calculations.
     * @param windRose the favourable probability interface
     */
    public void setWindRose(FavourableProbability windRose) {
        this.windRose = windRose;
    }

    public boolean isPrime2520() {
        return prime2520;
    }

    public boolean isgDisc() {
        return gDisc;
    }

    public void setgDisc(boolean gDisc) {
        this.gDisc = gDisc;
    }

    /**
     * @return Default favourable probability (0-1)
     */

    public double getDefaultOccurrence() {
        return defaultOccurrence;
    }

    /**
     * @param defaultOccurrence Default favourable probability (0-1)
     */

    public void setDefaultOccurrence(double defaultOccurrence) {
        this.defaultOccurrence = defaultOccurrence;
    }

    public AttenuationParameters setGDisc(boolean gDisc) {
        this.gDisc = gDisc;
        return this;
    }

    public AttenuationParameters setPrime2520(boolean prime2520) {
        this.prime2520 = prime2520;
        return this;
    }

    /**
     *
     * @param freq Frequency (Hz)
     * @param humidity Humidity %
     * @param pressure Pressure in pascal
     * @param T_kel Temperature in kelvin
     * @return Atmospheric absorption dB/km
     */
    public static double getCoefAttAtmosCnossos(double freq, double humidity, double pressure, double T_kel) {
        double tcor = T_kel/ Kref ;
        double xmol = humidity * Math.pow (10., 4.6151 - 6.8346 * Math.pow (K01 / T_kel, 1.261));

        double frqO = 24. + 40400. * xmol * ((.02 + xmol) / (0.391 + xmol)) ;
        double frqN = Math.pow (tcor,-0.5) * (9. + 280. * xmol * Math.exp (-4.17 * (Math.pow (tcor,-1./3.) - 1.))) ;


        double a1 = 0.01275 * Math.exp (-2239.1 / T_kel) / (frqO + (freq * freq / frqO)) ;
        double a2 = 0.10680 * Math.exp (-3352.0 / T_kel) / (frqN + (freq * freq / frqN)) ;
        double a0 = 8.686 * freq * freq
                * (1.84e-11 * Math.pow(tcor,0.5) + Math.pow(tcor,-2.5) * (a1 + a2)) ;

        return a0 * 1000;
    }



    /**
     * This function calculates the atmospheric attenuation coefficient of sound in air
     * ISO 9613-1:1993(F)
     * @param frequency acoustic frequency (Hz)
     * @param humidity relative humidity (in %) (0-100)
     * @param pressure atmospheric pressure (in Pa)
     * @param tempKelvin Temperature in Kelvin (in K)
     * @return atmospheric attenuation coefficient (db/km)
     */
    public static double getCoefAttAtmosSpps(double frequency, double humidity, double pressure, double tempKelvin) {
        // Sound celerity
        double cson = computeCelerity(tempKelvin);

        // Calculation of the molar fraction of water vapor
        double C = -6.8346 * Math.pow(K01 / tempKelvin, 1.261) + 4.6151;
        double Ps = Pref * Math.pow(10., C);
        double hmol = humidity * (Ps / Pref) * (pressure / Pref);

        // Classic and rotational absorption
        double Acr = (Pref / pressure) * (1.60E-10) * Math.sqrt(tempKelvin / Kref) * Math.pow(frequency, 2);

        // Vibratory oxygen absorption:!!123
        double Fr = (pressure / Pref) * (24. + 4.04E4 * hmol * (0.02 + hmol) / (0.391 + hmol));
        double Am = a8 * FmolO * Math.exp(-KvibO / tempKelvin) * Math.pow(KvibO / tempKelvin, 2);
        double AvibO = Am * (frequency / cson) * 2. * (frequency / Fr) / (1 + Math.pow(frequency / Fr, 2));

        // Vibratory nitrogen absorption
        Fr = (pressure / Pref) * Math.sqrt(Kref / tempKelvin) * (9. + 280. * hmol * Math.exp(-4.170 * (Math.pow(tempKelvin / Kref, -1. / 3.) - 1)));
        Am = a8 * FmolN * Math.exp(-KvibN / tempKelvin) * Math.pow(KvibN / tempKelvin, 2);
        double AvibN = Am * (frequency / cson) * 2. * (frequency / Fr) / (1 + Math.pow(frequency / Fr, 2));

        // Total absorption in dB/m
        double alpha = (Acr + AvibO + AvibN);

        return alpha * 1000;
    }

    //   /**
    //  * @param pressure Atmospheric pressure in pa. 1 atm is PropagationProcessData.Pref
    //  */
    public AttenuationParameters setPressure(double pressure) {
        this.pressure = pressure;
        this.alpha_atmo = getAtmoCoeffArray(freq_lvl_exact,  temperature,  pressure,  humidity);
        return this;
    }

    /**
     * Writes the attenuation parameters to an H2 database table. If the specified table does not exist,
     * it will create the table. Then it inserts or merges the data into the table for the given period.
     *
     * @param connection the database connection to the H2 instance
     * @param tableName the name of the table in the database
     * @param period the time period for which the parameters are being saved
     * @throws SQLException if a database access error occurs
     */
    public void writeToDatabase(Connection connection, String tableName, String period) throws SQLException {
        String createTableSQL = "CREATE TABLE IF NOT EXISTS " + tableName + " (" +
                "PERIOD VARCHAR PRIMARY KEY," +
                "WINDROSE VARCHAR," +
                "PRESSURE REAL," +
                "HUMIDITY REAL," +
                "GDISC BOOLEAN," +
                "PRIME2520 BOOLEAN," +
                "TEMPERATURE REAL)";

        try (var stmt = connection.createStatement()) {
            stmt.execute(createTableSQL);
        }

        String insertSQL = "INSERT INTO " + tableName +
                " (PERIOD, WINDROSE, PRESSURE, HUMIDITY, GDISC, PRIME2520, TEMPERATURE) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?)";

        try (var pstmt = connection.prepareStatement(insertSQL)) {
            pstmt.setString(1, period);
            pstmt.setString(2, windRose.getFavourableProbabilitySettings());
            pstmt.setDouble(3, pressure);
            pstmt.setDouble(4, humidity);
            pstmt.setBoolean(5, gDisc);
            pstmt.setBoolean(6, prime2520);
            pstmt.setDouble(7, getTemperature());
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
    public void readFromDatabase(ResultSet rs, Map<String, AttenuationParameters> cnossosParametersPerPeriod) throws SQLException {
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

    public static void parseFavourableProbabilityString(String occurrence, CnossosAttenuationParameters params) throws SQLException {
        if(occurrence.contains(",")) {
            // Parse the string encoded array
            String[] values = occurrence.split(",");
            double[] doubleValues = new double[values.length];
            for(int i = 0; i < values.length; i++) {
                doubleValues[i] = Double.parseDouble(values[i].trim());
            }
            params.windRose = new DiscreteFavourableProbability(doubleValues);
        } else {
            // We use a favourable occurrence generator
            FavourableProbability favourableProbability = DutchFavourableProbabilityFactory.getFavourableProbabilityGenerator(occurrence);
            if(favourableProbability != null) {
                params.windRose = favourableProbability;
            } else {
                throw new SQLException("Unknown favourable probability generator: " + occurrence);
            }
        }
    }

    /**
     * Converts a java.sql.Array to a double[] array.
     *
     * @param array the SQL Array containing double values
     * @return a double[] array or an empty array if the input is null
     * @throws SQLException if a database access error occurs
     */
    public static double[] convertSqlArrayToDoubleArray(Array array) throws SQLException {
        if (array == null) {
            return new double[0];
        }
        Object arrayObj = array.getArray();
        if (arrayObj instanceof Double[]) {
            return Arrays.stream((Double[]) arrayObj).mapToDouble(Double::doubleValue).toArray();
        } else if (arrayObj instanceof Object[]) {
            return Arrays.stream((Object[]) arrayObj)
                    .mapToDouble(o -> o instanceof Number ? ((Number) o).doubleValue() : 0.0)
                    .toArray();
        }
        return new double[0];
    }
}
