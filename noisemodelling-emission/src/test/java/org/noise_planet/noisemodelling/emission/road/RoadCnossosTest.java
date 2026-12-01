/**
 * NoiseModelling is a library capable of producing noise maps. It can be freely used either for research and education, as well as by experts in a professional use.
 * <p>
 * NoiseModelling is distributed under GPL 3 license. You can read a copy of this License in the file LICENCE provided with this software.
 * <p>
 * Official webpage : http://noise-planet.org/noisemodelling.html
 * Contact: contact@noise-planet.org
 */
package org.noise_planet.noisemodelling.emission.road;

import org.noise_planet.noisemodelling.emission.road.cnossos.RoadCnossos;
import org.noise_planet.noisemodelling.emission.road.cnossos.RoadCnossosParameters;
import java.io.IOException;
import org.junit.jupiter.api.Test;
import org.noise_planet.noisemodelling.emission.utils.Utils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;


/**
 * Test the Road model CNOSSOS as implemented in RoadCnossos.java
 * @author Pierre Aumond, Univ. Gustave eiffel
 */


public class RoadCnossosTest {
    private static final double EPSILON_TEST1 = 0.01;
    private static final int[] FREQUENCIES = new int[]{63, 125, 250, 500, 1000, 2000, 4000, 8000};
    private static final double[] A_WEIGHTING = new double[]{-26.2, -16.1, -8.6, -3.2, 0.0, 1.2, 1.0, -1.1};

    /** based on CNOSSOS_Road_Output.csv and the CNOSSOS_DLL_CONSOLE.exe**/
    @Test
    public void T02() throws IOException {
        double lv_speed = 70;
        int lv_per_hour = 1000;
        double mv_speed = 70;
        int mv_per_hour = 1000;
        double hgv_speed = 70;
        int hgv_per_hour = 1000;
        double wav_speed = 70;
        int wav_per_hour = 1000;
        double wbv_speed = 70;
        int wbv_per_hour = 1000;
        int FreqParam = 8000;
        double Temperature = 15;
        String RoadSurface = "NL01";
        double Pm_stud = 0.5;
        double Ts_stud = 4;
        double Junc_dist = 200;
        int Junc_type = 1;
        RoadCnossosParameters rsParameters = new RoadCnossosParameters(lv_speed, mv_speed, hgv_speed, wav_speed, wbv_speed, lv_per_hour, mv_per_hour, hgv_per_hour, wav_per_hour, wbv_per_hour, FreqParam, Temperature, RoadSurface, Ts_stud, Pm_stud, Junc_dist, Junc_type);
        rsParameters.setSlopePercentage_without_limit(10);
        rsParameters.setFileVersion(1);
        assertEquals(77.6711, RoadCnossos.evaluate(rsParameters), EPSILON_TEST1);
    }

    /** based on CNOSSOS_Road_Output.csv and the CNOSSOS_DLL_CONSOLE.exe**/
    @Test
    public void T03() throws IOException {
        double lv_speed = 40;
        int lv_per_hour = 582;
        double mv_speed = 43;
        int mv_per_hour = 500;
        double hgv_speed = 45;
        int hgv_per_hour = 400;
        double wav_speed = 35;
        int wav_per_hour = 1000;
        double wbv_speed = 32;
        int wbv_per_hour = 1100;
        int FreqParam = 1000;
        double Temperature = 5;
        String RoadSurface = "NL02";
        double Pm_stud = 0.5;
        double Ts_stud = 4;
        double Junc_dist = 200;
        int Junc_type = 1;
        RoadCnossosParameters rsParameters = new RoadCnossosParameters(lv_speed, mv_speed, hgv_speed, wav_speed, wbv_speed, lv_per_hour, mv_per_hour, hgv_per_hour, wav_per_hour, wbv_per_hour, FreqParam, Temperature, RoadSurface, Ts_stud, Pm_stud, Junc_dist, Junc_type);
        rsParameters.setSlopePercentage_without_limit(-5);
        rsParameters.setFileVersion(1);
        assertEquals(79.6814, RoadCnossos.evaluate(rsParameters), EPSILON_TEST1);
    }

    /** based on CNOSSOS_Road_Output.csv and the CNOSSOS_DLL_CONSOLE.exe**/
    @Test
    public void T04() throws IOException {
        double lv_speed = 40;
        int lv_per_hour = 58;
        double mv_speed = 43;
        int mv_per_hour = 50;
        double hgv_speed = 45;
        int hgv_per_hour = 40;
        double wav_speed = 35;
        int wav_per_hour = 100;
        double wbv_speed = 32;
        int wbv_per_hour = 100;
        int FreqParam = 8000;
        double Temperature = -5;
        String RoadSurface = "NL03";
        double Pm_stud = 0.5;
        double Ts_stud = 4.;
        double Junc_dist = 200;
        int Junc_type = 1;

        RoadCnossosParameters rsParameters = new RoadCnossosParameters(lv_speed, mv_speed, hgv_speed, wav_speed, wbv_speed, lv_per_hour, mv_per_hour, hgv_per_hour, wav_per_hour, wbv_per_hour, FreqParam, Temperature, RoadSurface, Ts_stud, Pm_stud, Junc_dist, Junc_type);
        rsParameters.setSlopePercentage_without_limit(-7);
        rsParameters.setFileVersion(1);
        assertEquals(58.8222, RoadCnossos.evaluate(rsParameters), EPSILON_TEST1);

    }

    /** based on CNOSSOS_Road_Output.csv and the CNOSSOS_DLL_CONSOLE.exe**/
    @Test
    public void T05() throws IOException {
        double lv_speed = 40;
        int lv_per_hour = 58;
        double mv_speed = 43;
        int mv_per_hour = 50;
        double hgv_speed = 45;
        int hgv_per_hour = 40;
        double wav_speed = 35;
        int wav_per_hour = 100;
        double wbv_speed = 32;
        int wbv_per_hour = 100;
        int FreqParam = 63;
        double Temperature = -5;
        String RoadSurface = "NL03";
        double Pm_stud = 0.5;
        double Ts_stud = 4.;
        double Junc_dist = 50;
        int Junc_type = 1;
        RoadCnossosParameters rsParameters = new RoadCnossosParameters(lv_speed, mv_speed, hgv_speed, wav_speed, wbv_speed, lv_per_hour, mv_per_hour, hgv_per_hour, wav_per_hour, wbv_per_hour, FreqParam, Temperature, RoadSurface, Ts_stud, Pm_stud, Junc_dist, Junc_type);
        rsParameters.setSlopePercentage_without_limit(-7);
        rsParameters.setFileVersion(1);
        assertEquals(82.785, RoadCnossos.evaluate(rsParameters), EPSILON_TEST1);
    }

    /** based on CNOSSOS_Road_Output.csv and the CNOSSOS_DLL_CONSOLE.exe**/
    @Test
    public void T06() throws IOException {
        double lv_speed = 70;
        int lv_per_hour = 1000;
        double mv_speed = 70;
        int mv_per_hour = 1000;
        double hgv_speed = 70;
        int hgv_per_hour = 1000;
        double wav_speed = 70;
        int wav_per_hour = 1000;
        double wbv_speed = 70;
        int wbv_per_hour = 1000;
        int FreqParam = 4000;
        double Temperature = 15;
        String RoadSurface = "NL01";
        double Pm_stud = 0.5;
        double Ts_stud = 4.;
        double Junc_dist = 30;
        int Junc_type = 2;
        RoadCnossosParameters rsParameters = new RoadCnossosParameters(lv_speed, mv_speed, hgv_speed, wav_speed, wbv_speed, lv_per_hour, mv_per_hour, hgv_per_hour, wav_per_hour, wbv_per_hour, FreqParam, Temperature, RoadSurface, Ts_stud, Pm_stud, Junc_dist, Junc_type);
        rsParameters.setSlopePercentage_without_limit(10);
        rsParameters.setFileVersion(1);
        assertEquals(85.4991, RoadCnossos.evaluate(rsParameters), EPSILON_TEST1);
    }

    @Test
    public void TestTableIII() {
        int Freq = 125;
        String VehCat = "2";
        final Double coeff = RoadCnossos.getCoeff("ar", Freq, VehCat, 1);
        assertEquals(88.7, coeff, EPSILON_TEST1);

    }


    @Test
    public void CnossosEmissionTest() throws IOException {
        String vehCat = "1";
        double vehiclePerHour = 1000;
        double vehicleSpeed = 20;
        double tsStud = 0.5;
        String surfRef = "NL01";
        double temperature = -5;
        double pmStud = 1;
        double slope = -15;
        double juncDist = 200;
        int juncType = 1;
        double[] expectedValues = new double[]{88.421, 77.1136, 75.5712, 75.6919, 73.6689, 71.3471, 68.1195, 63.4796};
        for (int idFreq = 1; idFreq < FREQUENCIES.length; idFreq++) {
            RoadCnossosParameters rsParameters = new RoadCnossosParameters(vehicleSpeed, vehicleSpeed, vehicleSpeed,
                    vehicleSpeed, vehicleSpeed, "1".equals(vehCat) ? vehiclePerHour : 0,
                    "2".equals(vehCat) ? vehiclePerHour : 0, "3".equals(vehCat) ? vehiclePerHour : 0,
                    "4a".equals(vehCat) ? vehiclePerHour : 0, "4b".equals(vehCat) ? vehiclePerHour : 0,
                    FREQUENCIES[idFreq], temperature, surfRef, tsStud, pmStud, juncDist, juncType);
            rsParameters.setSlopePercentage(slope);
            rsParameters.setFileVersion(1);
            assertEquals(expectedValues[idFreq], RoadCnossos.evaluate(rsParameters), EPSILON_TEST1, String.format("%d Hz", FREQUENCIES[idFreq]));
        }
    }

    @Test
    public void CnossosEmissionTestwithSlope() throws IOException {
        String vehCat = "1";
        double vehiclePerHour = 1000;
        double vehicleSpeed = 20;
        double tsStud = 0.5;
        String surfRef = "NL01";
        double temperature = -5;
        double pmStud = 1;
        double slope = -15;
        double juncDist = 200;
        int juncType = 1;
        double[] expectedValues = new double[]{88.421, 75.41, 73.88, 74.81, 72.98, 69.91, 66.45, 61.80};
        for (int idFreq = 1; idFreq < FREQUENCIES.length; idFreq++) {
            RoadCnossosParameters rsParameters = new RoadCnossosParameters(vehicleSpeed, vehicleSpeed, vehicleSpeed,
                    vehicleSpeed, vehicleSpeed, "1".equals(vehCat) ? vehiclePerHour : 0,
                    "2".equals(vehCat) ? vehiclePerHour : 0, "3".equals(vehCat) ? vehiclePerHour : 0,
                    "4a".equals(vehCat) ? vehiclePerHour : 0, "4b".equals(vehCat) ? vehiclePerHour : 0,
                    FREQUENCIES[idFreq], temperature, surfRef, tsStud, pmStud, juncDist, juncType);
            rsParameters.setSlopePercentage(slope);
            rsParameters.setWay(3);
            rsParameters.setFileVersion(1);
            double result = RoadCnossos.evaluate(rsParameters);
            assertEquals(expectedValues[idFreq], result, EPSILON_TEST1, String.format("%d Hz", FREQUENCIES[idFreq]));
        }
    }

    /**
     * Directive 2002/49/EC, Annex II, 2.2.4: the gradient correction applies to propulsion noise only, and a
     * bi-directional flow is split in two halves, one corrected for uphill and one for downhill. A two-way road
     * (WAY=3) must therefore give the energy mean of WAY=1 and WAY=2.
     */
    @Test
    public void testTwoWaySlope() throws IOException {
        for (int freq : FREQUENCIES) {
            double[] lw = new double[3];
            for (int way = 1; way <= 3; way++) {
                RoadCnossosParameters rsParameters = new RoadCnossosParameters(50, 50, 50, 50, 50, 900, 100, 100, 0, 0,
                        freq, 20, "DEF", 0, 0, 200, 1);
                rsParameters.setSlopePercentage(6);
                rsParameters.setWay(way);
                lw[way - 1] = RoadCnossos.evaluate(rsParameters);
            }
            double expected = 10 * Math.log10((Math.pow(10, lw[0] / 10) + Math.pow(10, lw[1] / 10)) / 2);
            assertEquals(expected, lw[2], EPSILON_TEST1, String.format("%d Hz", freq));
        }
    }

    @Test
    public void testWrongPavement() throws IOException {
        String vehCat="1";
        double vehiclePerHour = 1000;
        double vehicleSpeed = 20;
        double tsStud = 0.5;
        String surfRef = "wrongPavement";
        double temperature = -5;
        double pmStud = 1;
        double slope = -15;
        double juncDist = 200;
        int juncType = 1;
        double[] expectedValues = new double[]{88.421,77.09,75.54,75.01,72.79,71.13,68.07,63.44};
        for(int idFreq = 1; idFreq < FREQUENCIES.length; idFreq++) {
            RoadCnossosParameters rsParameters = new RoadCnossosParameters(vehicleSpeed, vehicleSpeed, vehicleSpeed,
                    vehicleSpeed, vehicleSpeed, "1".equals(vehCat) ? vehiclePerHour : 0,
                    "2".equals(vehCat) ? vehiclePerHour : 0, "3".equals(vehCat) ? vehiclePerHour : 0,
                    "4a".equals(vehCat) ? vehiclePerHour : 0, "4b".equals(vehCat) ? vehiclePerHour : 0,
                    FREQUENCIES[idFreq], temperature, surfRef, tsStud, pmStud, juncDist, juncType);
            rsParameters.setSlopePercentage(slope);
            rsParameters.setWay(3);
            rsParameters.setFileVersion(1);
            assertThrows(IOException.class, () -> RoadCnossos.evaluate(rsParameters));
        }
    }



    @Test
    public void testDefaultTemperature() {
        assertEquals(20., new RoadCnossosParameters().getTemperature(), EPSILON_TEST1);
    }

    @Test
    public void TGlobalBP() throws IOException {
        double lv_speed = 50;
        int lv_per_hour = 3747;
        double mv_speed = 50;
        int mv_per_hour = 0;
        double hgv_speed = 50;
        int hgv_per_hour = 479;
        double wav_speed = 50;
        int wav_per_hour = 0;
        double wbv_speed = 50;
        int wbv_per_hour = 0;

        double Temperature = 20;
        String RoadSurface = "FR_R2";
        double Pm_stud = 0;
        double Ts_stud = 0;
        double Junc_dist = 0;
        int Junc_type = 0;
        double globalLw = 0;
        for(int i = 0; i < FREQUENCIES.length; i++){
            RoadCnossosParameters rsParameters = new RoadCnossosParameters(lv_speed, mv_speed, hgv_speed, wav_speed, wbv_speed, lv_per_hour, mv_per_hour, hgv_per_hour, wav_per_hour, wbv_per_hour, FREQUENCIES[i], Temperature, RoadSurface, Ts_stud, Pm_stud, Junc_dist, Junc_type);
            rsParameters.setFileVersion(1);
            rsParameters.setWay(3);
            double lw = RoadCnossos.evaluate(rsParameters);
            globalLw += Utils.dbToW(A_WEIGHTING[i]+lw);
        }
        assertEquals(89.6, Utils.wToDba(globalLw), 0.1);
    }

    /** Test min and max speed */
    @Test
    public void TestMinMaxSpeed() throws IOException {
        String [] categories = {"1", "2", "3", "4a", "4b"};
        double vehiclePerHour = 1000;
        double vehicleSpeed = 200; //this is higher than allowed (150)
        double tsStud = 0.5;
        String surfRef = "NL01";
        int frequency = 1000;
        double temperature = -5;
        double pmStud = 1;
        double slope = -15;
        double juncDist = 200;
        int juncType = 1;
        for (String cat : categories) {
            RoadCnossosParameters rsParameters = new RoadCnossosParameters(vehicleSpeed, vehicleSpeed, vehicleSpeed,
                    vehicleSpeed, vehicleSpeed, "1".equals(cat) ? vehiclePerHour : 0,
                    "2".equals(cat) ? vehiclePerHour : 0, "3".equals(cat) ? vehiclePerHour : 0,
                    "4a".equals(cat) ? vehiclePerHour : 0, "4b".equals(cat) ? vehiclePerHour : 0,
                    frequency, temperature, surfRef, tsStud, pmStud, juncDist, juncType);

            double testSpeed = -1.;
            switch(cat) {
                case "1":
                    testSpeed = rsParameters.getSpeedLv();
                    break;
                case "2":
                    testSpeed = rsParameters.getSpeedMv();
                    break;
                case "3":
                    testSpeed = rsParameters.getSpeedHgv();
                    break;
                case "4a":
                    testSpeed = rsParameters.getSpeedWav();
                    break;
                case "4b":
                    testSpeed = rsParameters.getSpeedWbv();
                    break;
            }
            assertEquals(150., testSpeed);
        }

        vehicleSpeed = 5.; //lower than minimum speed (20)
        for (String cat : categories) {
            RoadCnossosParameters rsParameters = new RoadCnossosParameters(vehicleSpeed, vehicleSpeed, vehicleSpeed,
                    vehicleSpeed, vehicleSpeed, "1".equals(cat) ? vehiclePerHour : 0,
                    "2".equals(cat) ? vehiclePerHour : 0, "3".equals(cat) ? vehiclePerHour : 0,
                    "4a".equals(cat) ? vehiclePerHour : 0, "4b".equals(cat) ? vehiclePerHour : 0,
                    frequency, temperature, surfRef, tsStud, pmStud, juncDist, juncType);

            double testSpeed = -1.;
            switch(cat) {
                case "1":
                    testSpeed = rsParameters.getSpeedLv();
                    break;
                case "2":
                    testSpeed = rsParameters.getSpeedMv();
                    break;
                case "3":
                    testSpeed = rsParameters.getSpeedHgv();
                    break;
                case "4a":
                    testSpeed = rsParameters.getSpeedWav();
                    break;
                case "4b":
                    testSpeed = rsParameters.getSpeedWbv();
                    break;
            }
            assertEquals(20., testSpeed);
        }
    }

    /** Bounds must also be applied when speeds come from road characteristics */
    @Test
    public void TestSpeedFromRoadCaracteristicsBounds() throws IOException {
        RoadCnossosParameters rsParameters = new RoadCnossosParameters();
        // Road type 3/subtype 1 returns the light vehicle speed for every category
        rsParameters.setSpeedFromRoadCaracteristics(200., 200., false, 200., 31);
        assertEquals(150., rsParameters.getSpeedLv());
        assertEquals(150., rsParameters.getSpeedMv());
        assertEquals(150., rsParameters.getSpeedHgv());
        assertEquals(150., rsParameters.getSpeedWav());
        assertEquals(150., rsParameters.getSpeedWbv());

        rsParameters.setSpeedFromRoadCaracteristics(5., 5., false, 5., 31);
        assertEquals(20., rsParameters.getSpeedLv());
        assertEquals(20., rsParameters.getSpeedMv());
        assertEquals(20., rsParameters.getSpeedHgv());
        assertEquals(20., rsParameters.getSpeedWav());
        assertEquals(20., rsParameters.getSpeedWbv());
    }
}