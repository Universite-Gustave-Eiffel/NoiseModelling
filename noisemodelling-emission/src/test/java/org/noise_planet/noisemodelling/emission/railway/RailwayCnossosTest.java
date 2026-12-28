/**
 * NoiseModelling is a library capable of producing noise maps. It can be freely used either for research and education, as well as by experts in a professional use.
 * <p>
 * NoiseModelling is distributed under GPL 3 license. You can read a copy of this License in the file LICENCE provided with this software.
 * <p>
 * Official webpage : http://noise-planet.org/noisemodelling.html
 * Contact: contact@noise-planet.org
 */

package org.noise_planet.noisemodelling.emission.railway;

import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.noise_planet.noisemodelling.emission.LineSource;
import org.noise_planet.noisemodelling.emission.railway.cnossos.RailWayCnossosParameters;
import org.noise_planet.noisemodelling.emission.railway.cnossos.RailwayCnossos;
import org.noise_planet.noisemodelling.emission.railway.cnossos.RailwayTrackCnossosParameters;
import org.noise_planet.noisemodelling.emission.railway.cnossos.RailwayVehicleCnossosParameters;
import org.noise_planet.noisemodelling.emission.utils.Utils;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;


/**
 * Test the Railway model CNOSSOS as implemented in RailwayCnossos.java
 * @author Adrien Le Bellec - univ Gustave eiffel
 * @author Olivier Chiello, Univ Gustave Eiffel
 */

public class RailwayCnossosTest {
    private static final double EPSILON_TEST1 = 0.0001;
    RailwayCnossos railwayCnossos = new RailwayCnossos();

    @Test
    public void testUnknownVehicle() throws IOException {

        railwayCnossos.setVehicleDataFile("RailwayVehiclesCnossos.json");
        railwayCnossos.setTrainSetDataFile("RailwayTrainsets.json");
        railwayCnossos.setRailwayDataFile("RailwayEmissionCnossos.json");


        String vehCat = "notsupported";

        double vehicleSpeed = 80;
        int rollingCondition = 0;
        double idlingTime = 0;

        int nTracks = 2;
        String trackTransfer = "7";
        String railRoughness = "3";
        String impactNoise = "1";
        String bridgeTransfert = "0";
        int curvature = 0;
        boolean isTunnel = false;

        double vMaxInfra = 160;
        double vehicleCommercial = 120;

        double vehiclePerHour = (1000 * vehicleSpeed); //for one vehicle

        RailwayVehicleCnossosParameters vehicleParameters = new RailwayVehicleCnossosParameters(vehCat, vehicleSpeed, vehiclePerHour, rollingCondition, idlingTime);
        vehicleParameters.setFileVersion("EU");
        RailwayTrackCnossosParameters trackParameters = new RailwayTrackCnossosParameters(vMaxInfra, trackTransfer, railRoughness,
                impactNoise, bridgeTransfert, curvature, vehicleCommercial, isTunnel, nTracks);
        var t = assertThrows(IllegalArgumentException.class, () -> railwayCnossos.evaluate(vehicleParameters, trackParameters));

        assertTrue(t.getMessage().contains("not found must be one of"));
    }

    @Test
    public void Test_Cnossos_Rail_emission_section_1() throws IOException {

        railwayCnossos.setVehicleDataFile("outdated/RailwayVehiclesCnossos_2015.json");
        railwayCnossos.setTrainSetDataFile("RailwayTrainsets.json");
        railwayCnossos.setRailwayDataFile("outdated/RailwayCnossosEU_2020.json");

        double[] expectedValuesLWRolling = new double[]{46.6292393707431, 47.5930887825746, 49.4885539543655, 50.8452515062722, 48.2904168235536, 47.5599118826212, 48.3659880536885, 53.6850278385126, 55.1794804329062, 56.4435891375742, 57.3811010252223, 58.0623572653650, 59.8295159717300, 59.4546602463242, 56.5427214224336, 52.1790459841615, 54.5278138699040, 53.2809012600130, 51.1582349752733, 48.8021326510878, 49.2065949846659, 48.6821233578964, 48.6765663190977, 50.2184119171958};
        double[] expectedValuesLWTractionA = new double[]{46.8200805302231, 42.7200805302231, 40.5200805302231, 42.5200805302231, 40.7200805302231, 40.7200805302231, 40.9200805302231, 42.7200805302231, 42.5200805302231, 43.6200805302231, 43.5200805302231, 46.5200805302231, 43.1200805302231, 43.0200805302231, 43.0200805302231, 42.0200805302231, 42.0200805302231, 47.3200805302231, 40.4200805302231, 37.4200805302231, 34.9200805302231, 32.0200805302231, 29.4200805302231, 27.1200805302231};
        double[] expectedValuesLWTractionB = new double[]{51.1200805302231, 47.9200805302231, 43.4200805302231, 41.9200805302231, 41.2200805302231, 41.5200805302231, 40.8200805302231, 40.6200805302231, 40.3200805302231, 40.7200805302231, 40.7200805302231, 44.7200805302231, 40.6200805302231, 40.9200805302231, 40.8200805302231, 41.0200805302231, 41.1200805302231, 46.2200805302231, 39.4200805302231, 36.6200805302231, 33.9200805302231, 31.3200805302231, 28.8200805302231, 26.6200805302231};
        String[] typeNoise = new String[] {"ROLLING", "TRACTIONA", "TRACTIONB"};
        double[][]expectedValues ={expectedValuesLWRolling,expectedValuesLWTractionA,expectedValuesLWTractionB};

        // Initiate Train
        String vehCat = "SNCF-BB66400";
        double vehicleSpeed = 80;
        int rollingCondition = 0;
        double idlingTime = 0;
        double nBUnit = 1;

        // Initiate Section Train
        int nTracks = 2;
        String trackTransfer = "7";
        String railRoughness = "3";
        String impactNoise = "1";
        String bridgeTransfert = "0";
        int curvature = 0;
        boolean isTunnel = false;
        double vMaxInfra = 160;
        double vehicleCommercial = 140;
        double tDay = 1;
        double tEvening = 1;
        double tNight = 1;

        // Compute deltaT
        double vehiclePerHour = (1000 * vehicleSpeed); //for one vehicle
        double deltaL0 = 10 * Math.log10(vehiclePerHour * nTracks);
        double deltaTDay = 10 * Math.log10(tDay) - deltaL0;
        double deltaTEvening = 10 * Math.log10(tEvening) - deltaL0;
        double deltaTNight = 10 * Math.log10(tNight) - deltaL0;
        double[] deltaTime = {deltaTDay, deltaTEvening, deltaTNight};

        RailwayVehicleCnossosParameters vehicleParameters = new RailwayVehicleCnossosParameters(vehCat, vehicleSpeed, vehiclePerHour, rollingCondition, idlingTime);
        RailwayTrackCnossosParameters trackParameters = new RailwayTrackCnossosParameters(vMaxInfra, trackTransfer, railRoughness,
                impactNoise, bridgeTransfert, curvature, vehicleCommercial, isTunnel, nTracks);
        RailWayParameters lWRailWay = railwayCnossos.evaluate(vehicleParameters, trackParameters);



        for(int i=0;i<typeNoise.length;i++) {
            double[] lWextract =lWRailWay.getRailwaySourceList().get(typeNoise[i]).getlW();
            double[] lWCalculate = Utils.trainLWmperFreq(lWextract, nBUnit, deltaTime[0]);
            // Compare with expected Values
            for (int idFreq = 0; idFreq < 24; idFreq++) {
                assertEquals(expectedValues[i][idFreq], lWCalculate[idFreq], EPSILON_TEST1);
            }
        }
    }

    @Test
    public void Test_Cnossos_Rail_emission_section_2() throws IOException {

        railwayCnossos.setVehicleDataFile("outdated/RailwayVehiclesCnossos_2015.json");
        railwayCnossos.setTrainSetDataFile("RailwayTrainsets.json");
        railwayCnossos.setRailwayDataFile("outdated/RailwayCnossosEU_2020.json");
        // Expected Values
        double[] expectedValuesLWRolling = new double[]{48.8558120754610, 49.8022495046114, 52.6190816567800, 54.9827317044126, 52.6198714731268, 52.0719263055588, 53.2602304580188, 58.0805917913097, 58.3554077643382, 58.3448042034073, 58.4874453948056, 59.0663600584718, 61.0940182002863, 60.5515194491366, 57.6846637638499, 53.6772936766348, 56.6134259722089, 55.0690316906040, 52.6851188827522, 50.3848346464119, 50.1109233138243, 48.9679011382931, 48.7652162850711, 50.1991569375610};
        String[] typeNoise = new String[] {"ROLLING"};
        double[][]expectedValues ={expectedValuesLWRolling};
        // Initiate Train
        String vehCat = "SNCF-BB66400";
        double vehicleSpeed = 80;
        int rollingCondition = 0;
        double idlingTime = 0;
        double nBUnit=1;

        // Initiate Section Train
        int nTracks = 2;
        String trackTransfer = "7";
        String railRoughness = "3";
        String impactNoise = "3";
        String bridgeTransfert = "0";
        int curvature = 0;
        boolean isTunnel = false;

        double vMaxInfra = 160;
        double vehicleCommercial = 120;

        double tDay = 1;
        double tEvening = 1;
        double tNight = 1;

        // Compute deltaT
        double vehiclePerHour = (1000 * vehicleSpeed); //for one vehicle
        double deltaL0 = 10 * Math.log10(vehiclePerHour * nTracks);
        double deltaTDay = 10 * Math.log10(tDay) - deltaL0;
        double deltaTEvening = 10 * Math.log10(tEvening) - deltaL0;
        double deltaTNight = 10 * Math.log10(tNight) - deltaL0;
        double[] deltaTime = {deltaTDay, deltaTEvening, deltaTNight};

        RailwayVehicleCnossosParameters vehicleParameters = new RailwayVehicleCnossosParameters(vehCat, vehicleSpeed, vehiclePerHour, rollingCondition, idlingTime);

        RailwayTrackCnossosParameters trackParameters = new RailwayTrackCnossosParameters(vMaxInfra, trackTransfer, railRoughness,
                impactNoise, bridgeTransfert, curvature, vehicleCommercial, isTunnel, nTracks);
        RailWayParameters lWRailWay = railwayCnossos.evaluate(vehicleParameters, trackParameters);
        for(int i=0;i<typeNoise.length;i++) {
            double[] lWextract =lWRailWay.getRailwaySourceList().get(typeNoise[i]).getlW();
            double[] lWCalculate = Utils.trainLWmperFreq(lWextract, nBUnit, deltaTime[0]);

            for (int idFreq = 0; idFreq < 24; idFreq++) {
                assertEquals(expectedValues[i][idFreq], lWCalculate[idFreq], EPSILON_TEST1);
            }
        }
    }

    @Test
    public void Test_Cnossos_Rail_emission_section_3() throws IOException {

        railwayCnossos.setVehicleDataFile("outdated/RailwayVehiclesCnossos_2015.json");
        railwayCnossos.setTrainSetDataFile("RailwayTrainsets.json");
        railwayCnossos.setRailwayDataFile("outdated/RailwayCnossosEU_2020.json");
        // Expected Values



        double[] expectedValuesLWRolling = new double[]{43.6189394141033, 44.5827888259348, 46.4782539977257, 47.8349515496324, 45.2801168669138, 44.5496119259814, 45.3556880970487, 50.6747278818728, 52.1691804762664, 53.4332891809344, 54.3708010685824, 55.0520573087252, 56.8192160150902, 56.4443602896844, 53.5324214657937, 49.1687460275217, 51.5175139132642, 50.2706013033732, 48.1479350186335, 45.7918326944480, 46.1962950280260, 45.6718234012566, 45.6662663624579, 47.2081119605560};
        double[] expectedValuesLWBridge =  new double[]{53.4064322512979, 54.3499685472886, 56.2924540054254, 57.4444307066413, 56.0900193703882, 55.8502250610051, 50.7721160645622, 54.7317727337818, 56.5404858240050, 60.0218380334676, 61.7033095040006, 61.8142981051627, 62.8153145127749, 61.2196848707035, 58.2182958096731, 47.3309868239592, 41.8935037544371, 40.8113617891334, 30.5886955043938, 20.2771930613778, 15.7189346338194, 7.94781324243026, 2.97616886593438, -0.449350103540810};
        String[] typeNoise = new String[] {"ROLLING","BRIDGE"};
        double[][]expectedValues ={expectedValuesLWRolling,expectedValuesLWBridge};

        //Initiate Train
        String vehCat = "SNCF-BB66400";
        double vehicleSpeed = 80;
        int rollingCondition = 0;
        double idlingTime = 0;
        double nBUnit=1;

        //Initiate Section Train
        int nTracks = 4;
        String trackTransfer = "7";
        String railRoughness = "3";
        String impactNoise = "1";
        String bridgeTransfert = "3";
        int curvature = 0;
        boolean isTunnel = false;
        double vMaxInfra = 160;
        double vehicleCommercial = 120;

        double tDay = 1;
        double tEvening = 1;
        double tNight = 1;
        // Compute deltaT
        double vehiclePerHour = (1000 * vehicleSpeed); //for one vehicle
        double deltaL0 = 10 * Math.log10(vehiclePerHour * nTracks);
        double deltaTDay = 10 * Math.log10(tDay) - deltaL0;
        double deltaTEvening = 10 * Math.log10(tEvening) - deltaL0;
        double deltaTNight = 10 * Math.log10(tNight) - deltaL0;
        double[] deltaTime = {deltaTDay, deltaTEvening, deltaTNight};

        RailwayVehicleCnossosParameters vehicleParameters = new RailwayVehicleCnossosParameters(vehCat, vehicleSpeed, vehiclePerHour, rollingCondition, idlingTime);

        RailwayTrackCnossosParameters trackParameters = new RailwayTrackCnossosParameters(vMaxInfra, trackTransfer, railRoughness,
                impactNoise, bridgeTransfert, curvature, vehicleCommercial, isTunnel, nTracks);

        RailWayParameters lWRailWay = railwayCnossos.evaluate(vehicleParameters, trackParameters);

        for(int i=0;i<typeNoise.length;i++) {
            double[] lWextract =lWRailWay.getRailwaySourceList().get(typeNoise[i]).getlW();
            double[] lWCalculate = Utils.trainLWmperFreq(lWextract, nBUnit, deltaTime[0]);
            // Compare with expected Values

            for (int idFreq = 0; idFreq < 24; idFreq++) {
                assertEquals(expectedValues[i][idFreq], lWCalculate[idFreq], EPSILON_TEST1);
            }
        }

    }

    @Test
    public void Test_Cnossos_Rail_emission_section_4() throws IOException {

        railwayCnossos.setVehicleDataFile("outdated/RailwayVehiclesCnossos_2015.json");
        railwayCnossos.setTrainSetDataFile("RailwayTrainsets.json");
        railwayCnossos.setRailwayDataFile("outdated/RailwayCnossosEU_2020.json");
        //Expected Values
        double[] expectedValuesLWRollingD = new double[]{42.6404771675620, 43.5910373590843, 45.4561741539910, 46.7738578307475, 44.2021258669130, 43.0769503533681, 42.5446270340284, 47.9245087171835, 49.7408801756753, 54.0547682690413, 57.8411010914020, 57.7712628275911, 57.8567869876332, 56.1284392930146, 52.7224236166795, 47.7647814161907, 50.3497784777150, 49.1090932979325, 47.0154627340552, 44.6497040308440, 45.0758993562478, 44.5895316388443, 44.6178872623470, 46.1923682928691};
        double[] expectedValuesLWRollingE = new double[]{41.3910898014790, 42.3416499930013, 44.2067867879080, 45.5244704646645, 42.9527385008300, 41.8275629872851, 41.2952396679454, 46.6751213511005, 48.4914928095923, 52.8053809029583, 56.5917137253190, 56.5218754615081, 56.6073996215502, 54.8790519269316, 51.4730362505965, 46.5153940501077, 49.1003911116320, 47.8597059318495, 45.7660753679722, 43.4003166647610, 43.8265119901648, 43.3401442727613, 43.3684998962640, 44.9429809267861};
        double[] expectedValuesLWRollingN = new double[]{40.5992773410028, 41.5498375325250, 43.4149743274318, 44.7326580041883, 42.1609260403538, 41.0357505268088, 40.5034272074691, 45.8833088906242, 47.6996803491161, 52.0135684424821, 55.7999012648427, 55.7300630010319, 55.8155871610740, 54.0872394664553, 50.6812237901202, 45.7235815896315, 48.3085786511557, 47.0678934713732, 44.9742629074959, 42.6085042042847, 43.0346995296885, 42.5483318122851, 42.5766874357877, 44.15116846630993};

        double[] expectedValuesLW_Traction_A_D = new double[]{42.8406804435028, 38.7406804435028, 36.5406804435028, 38.5406804435028, 36.7406804435028, 36.7406804435028, 36.9406804435028, 38.7406804435028, 38.5406804435028, 39.6406804435028, 39.5406804435028, 42.5406804435028, 39.1406804435028, 39.0406804435028, 39.0406804435028, 38.0406804435028, 38.0406804435028, 43.3406804435028, 36.4406804435028, 33.4406804435028, 30.9406804435028, 28.0406804435028, 25.4406804435028, 23.1406804435028};
        double[] expectedValuesLW_Traction_A_E = new double[]{41.5912930774198, 37.4912930774198, 35.2912930774198, 37.2912930774198, 35.4912930774198, 35.4912930774198, 35.6912930774198, 37.4912930774198, 37.2912930774198, 38.3912930774198, 38.2912930774198, 41.2912930774198, 37.8912930774198, 37.7912930774198, 37.7912930774198, 36.7912930774198, 36.7912930774198, 42.0912930774198, 35.1912930774198, 32.1912930774198, 29.6912930774198, 26.7912930774198, 24.1912930774198, 21.8912930774198};
        double[] expectedValuesLW_Traction_A_N = new double[]{40.7994806169435, 36.6994806169435, 34.4994806169435, 36.4994806169435, 34.6994806169435, 34.6994806169435, 34.8994806169435, 36.6994806169435, 36.4994806169435, 37.5994806169435, 37.4994806169435, 40.4994806169435, 37.0994806169435, 36.9994806169435, 36.9994806169435, 35.9994806169435, 35.9994806169435, 41.2994806169435, 34.3994806169435, 31.3994806169435, 28.8994806169435, 25.9994806169435, 23.3994806169435, 21.0994806169435};

        double[] expectedValuesLW_Traction_B_D = new double[]{47.1406804435028, 43.9406804435028, 39.4406804435028, 37.9406804435028, 37.2406804435028, 37.5406804435028, 36.8406804435028, 36.6406804435028, 36.3406804435028, 36.7406804435028, 36.7406804435028, 40.7406804435028, 36.6406804435028, 36.9406804435028, 36.8406804435028, 37.0406804435028, 37.1406804435028, 42.2406804435028, 35.4406804435028, 32.6406804435028, 29.9406804435028, 27.3406804435028, 24.8406804435028, 22.6406804435028};
        double[] expectedValuesLW_Traction_B_E = new double[]{45.8912930774198, 42.6912930774198, 38.1912930774198, 36.6912930774198, 35.9912930774198, 36.2912930774198, 35.5912930774198, 35.3912930774198, 35.0912930774198, 35.4912930774198, 35.4912930774198, 39.4912930774198, 35.3912930774198, 35.6912930774198, 35.5912930774198, 35.7912930774198, 35.8912930774198, 40.9912930774198, 34.1912930774198, 31.3912930774198, 28.6912930774198, 26.0912930774198, 23.5912930774198, 21.3912930774198};
        double[] expectedValuesLW_Traction_B_N = new double[]{45.0994806169435, 41.8994806169435, 37.3994806169435, 35.8994806169435, 35.1994806169435, 35.4994806169435, 34.7994806169435, 34.5994806169435, 34.2994806169435, 34.6994806169435, 34.6994806169435, 38.6994806169435, 34.5994806169435, 34.8994806169435, 34.7994806169435, 34.9994806169435, 35.0994806169435, 40.1994806169435, 33.3994806169435, 30.5994806169435, 27.8994806169435, 25.2994806169435, 22.7994806169435, 20.5994806169436};
        double[][] expectedValuesLWRollingEvent = {expectedValuesLWRollingD,expectedValuesLWRollingE,expectedValuesLWRollingN};
        double[][] expectedValuesLW_Traction_AEvent = {expectedValuesLW_Traction_A_D,expectedValuesLW_Traction_A_E,expectedValuesLW_Traction_A_N};
        double[][] expectedValuesLW_Traction_BEvent = {expectedValuesLW_Traction_B_D,expectedValuesLW_Traction_B_E,expectedValuesLW_Traction_B_N};

        String[] typeNoise = new String[] {"ROLLING","TRACTIONA","TRACTIONB"};
        // Initiate Train
        String vehCat = "SNCF-BB66400";
        double vehicleSpeed = 80;
        int rollingCondition = 0;
        double idlingTime = 0;
        double nBUnit=1;

        // Initiate Section Train
        int nTracks = 2;
        String trackTransfer = "9";
        String railRoughness = "3";
        String impactNoise = "1";
        String bridgeTransfert = "0";
        int curvature = 0;
        boolean isTunnel = false;

        double vMaxInfra = 160;
        double vehicleCommercial = 120;


        double tDay = 0.4;
        double tEvening = 0.3;
        double tNight = 0.25;
        // Compute deltaT
        double vehiclePerHour = (1000 * vehicleSpeed); //for one vehicle
        double deltaL0 = 10 * Math.log10(vehiclePerHour * nTracks);
        double deltaTDay = 10 * Math.log10(tDay) - deltaL0;
        double deltaTEvening = 10 * Math.log10(tEvening) - deltaL0;
        double deltaTNight = 10 * Math.log10(tNight) - deltaL0;
        double[] deltaTimes = {deltaTDay, deltaTEvening, deltaTNight};

        RailwayVehicleCnossosParameters vehicleParameters = new RailwayVehicleCnossosParameters(vehCat, vehicleSpeed, vehiclePerHour, rollingCondition, idlingTime);
        vehicleParameters.setFileVersion("EU");

        RailwayTrackCnossosParameters trackParameters = new RailwayTrackCnossosParameters(vMaxInfra, trackTransfer, railRoughness,
                impactNoise, bridgeTransfert, curvature, vehicleCommercial, isTunnel, nTracks);
        RailWayParameters lWRailWay = railwayCnossos.evaluate(vehicleParameters, trackParameters);

        for(int timeEvent=0;timeEvent<3;timeEvent++){
            double[] expectedValuesLWRolling = expectedValuesLWRollingEvent[timeEvent];
            double[] expectedValuesLW_Traction_A = expectedValuesLW_Traction_AEvent[timeEvent];
            double[] expectedValuesLW_Traction_B = expectedValuesLW_Traction_BEvent[timeEvent];
            double[][] expectedValues={expectedValuesLWRolling,expectedValuesLW_Traction_A,expectedValuesLW_Traction_B};
            // Loop through time periods and sources
            double deltaTime = deltaTimes[timeEvent];
            for(int i=0;i<typeNoise.length;i++) {
                double[] lWextract =lWRailWay.getRailwaySourceList().get(typeNoise[i]).getlW();
                double[] lWCalculate = Utils.trainLWmperFreq(lWextract, nBUnit, deltaTime);
                // Compare with expected Values
                for (int idFreq = 0; idFreq < 24; idFreq++) {
                    assertEquals(expectedValues[i][idFreq], lWCalculate[idFreq], EPSILON_TEST1);
                    assertEquals(expectedValues[i][idFreq], lWCalculate[idFreq], EPSILON_TEST1);
                    assertEquals(expectedValues[i][idFreq], lWCalculate[idFreq], EPSILON_TEST1);
                }
            }
        }
    }

    @Test
    public void Test_Cnossos_Rail_emission_section_5() throws IOException {

        railwayCnossos.setVehicleDataFile("outdated/RailwayVehiclesCnossos_2015.json");
        railwayCnossos.setTrainSetDataFile("RailwayTrainsets.json");
        railwayCnossos.setRailwayDataFile("outdated/RailwayCnossosEU_2020.json");

        double[] expectedValuesLWRollingD = new double[]{47.7199784303383, 46.6373500197407, 47.5746274905144, 48.3703539802185, 46.2675651252735, 46.2310216552004, 47.8657929807705, 52.4870554782329, 53.4888622008510, 54.6058296351649, 56.0735102397003, 58.4638018780599, 62.7550547736661, 63.7079480700318, 61.8076260152340, 58.6865483442482, 56.9403539907571, 54.8599363766028, 51.8581040082627, 50.0125475567401, 48.6157638608204, 47.8367876898274, 47.9799324589047, 48.7582464234620};
        double[] expectedValuesLWRollingE = new double[]{47.8571829614869, 46.7732050390623, 47.6506127109726, 48.4168836176017, 46.3293364657628, 46.2802237721835, 47.9116568555002, 52.3287065988391, 53.1930830743483, 54.2620051372838, 55.8479959069512, 58.4967938542149, 62.9419436471401, 63.9013473705835, 62.0120607917139, 58.8930621893192, 56.9268553818294, 54.8468917160064, 51.8988549847039, 50.0579923845351, 48.4551649678345, 47.7093100391959, 47.8349400566818, 48.4741136024671};
        double[] expectedValuesLWRollingN = new double[]{47.6550494158079, 46.5226303713398, 47.4106028835756, 48.4407576645179, 46.4034730969771, 46.4770361807175, 48.1656246565140, 52.5240498237184, 53.4842870971719, 54.6527419944393, 56.3631286063783, 58.9604117585307, 62.9752214230911, 63.5216958919278, 61.4144140088496, 58.0294112081655, 55.8606520220967, 54.2000961881971, 52.0069031550937, 49.8774182810710, 48.3779274277123, 48.0342127338294, 47.9829283612748, 48.6605357647818};
                double[][] expectedValuesLWRollingEvent = {expectedValuesLWRollingD,expectedValuesLWRollingE,expectedValuesLWRollingN};


        String[] vehCats = {"SNCF-BB66400", "RMR-Cat-1", "RMR-Cat-9-a"};
        double[] vehicleSpeeds = {80, 120, 100};
        int[] rollingConditions = {0, 0, 0, 0};
        double[] idlingTimes = {0, 0, 0, 0};
        double[] nBUnits = {1, 1, 1};
        double[] tDays = {0.4, 0.5, 0.2};
        double[] tEvenings = {0.3, 0.5, 0.3};
        double[] tNights = {0.25, 0.2, 0.7};

        RailWayParameters[] lWRailWays = new RailWayParameters[vehCats.length];

        int nTracks = 2;
        String trackTransfer = "7";
        String railRoughness = "4";
        String impactNoise = "1";
        String bridgeTrasnfert = "0";
        int curvature = 0;
        boolean isTunnel = false;

        double vMaxInfra = 160;
        double vehicleCommercial = 120;

        RailwayTrackCnossosParameters trackParameters = new RailwayTrackCnossosParameters(vMaxInfra, trackTransfer, railRoughness,
                impactNoise, bridgeTrasnfert, curvature, vehicleCommercial, isTunnel, nTracks);
        double[] rolling = new double[24];

        double[][] lWRolling = new double[vehCats.length][24];
        double[] LWRollingTotal = new double[24];

        for (int timeEvent = 0; timeEvent < 3; timeEvent++) {
            double[] expectedValuesLWRolling = expectedValuesLWRollingEvent[timeEvent];

            for (int i = 0; i < vehCats.length; i++) {
                double vehiclePerHour = 1000 * vehicleSpeeds[i];
                double deltaL0 = 10 * Math.log10(vehiclePerHour * nTracks);
                double deltaTDay = 10 * Math.log10(tDays[i]) - deltaL0;
                double deltaTEvening = 10 * Math.log10(tEvenings[i]) - deltaL0;
                double deltaTNight = 10 * Math.log10(tNights[i]) - deltaL0;

                // Precompute delta times in an array
                double[] deltaTimes = {deltaTDay, deltaTEvening, deltaTNight};

                RailwayVehicleCnossosParameters vehicleParameters = new RailwayVehicleCnossosParameters(
                        vehCats[i], vehicleSpeeds[i], vehiclePerHour, rollingConditions[i], idlingTimes[i]);
                lWRailWays[i] = railwayCnossos.evaluate(vehicleParameters, trackParameters);

                rolling=lWRailWays[i].getRailwaySourceList().get("ROLLING").getlW();

                // Loop through time periods and sources
                double deltaTime = deltaTimes[timeEvent];

                // Batch process the sources
                lWRolling[i] = Utils.trainLWmperFreq(rolling, nBUnits[i], deltaTime);
            }

            // Summing results for each frequency and Compare with expected Values
            for (int idFreq = 0; idFreq < 24; idFreq++) {
                LWRollingTotal[idFreq] = Utils.sumDbValues(lWRolling[0][idFreq], Utils.sumDbValues(lWRolling[1][idFreq], lWRolling[2][idFreq]));
                assertEquals(expectedValuesLWRolling[idFreq], LWRollingTotal[idFreq], EPSILON_TEST1);
            }
        }
    }

    @Test
    public void Test_Cnossos_Rail_emission_section_6() throws IOException {

        railwayCnossos.setVehicleDataFile("RailwayVehiclesCnossos.json");
        railwayCnossos.setTrainSetDataFile("RailwayTrainsets.json");
        railwayCnossos.setRailwayDataFile("RailwayEmissionCnossos.json");

        double[] expectedValuesLWRolling = new double[]{48.5606, 49.5910, 51.5763, 56.4920, 55.5831, 55.4623, 55.2207, 56.4663, 56.3912,
                56.7350, 56.4837, 59.9648, 62.8745, 62.6585, 59.6990, 57.3252, 59.7649, 61.1898, 60.5615, 58.7027, 55.6686, 49.3786, 48.0600, 45.9195};

        // Initiate Section Train
        String vehCat = "SNCF2";
        double vehicleSpeed = 80;
        int rollingCondition = 0;
        double idlingTime = 0;
        // Set : Take into account the number of units
        double nBUnit = 2;

        // Initiate Section Train
        int nTracks = 2;
        String trackTransfer = "SNCF5";
        String railRoughness = "SNCF1";
        String impactNoise = "";
        String bridgeTransfert = "";
        int curvature = 0;
        boolean isTunnel = false;

        double vMaxInfra = 160;
        double vehicleCommercial = 120;

        double tDay = 1;
        double vehiclePerHour = (1000 * vehicleSpeed); //for one vehicle
        double deltaL0 = 10 * Math.log10(vehiclePerHour * nTracks);
        double deltaTDay = 10 * Math.log10(tDay) - deltaL0;

        RailwayVehicleCnossosParameters vehicleParameters = new RailwayVehicleCnossosParameters(vehCat, vehicleSpeed, vehiclePerHour, rollingCondition, idlingTime);
        vehicleParameters.setFileVersion("FR");
        RailwayTrackCnossosParameters trackParameters = new RailwayTrackCnossosParameters(vMaxInfra, trackTransfer, railRoughness,
                impactNoise, bridgeTransfert, curvature, vehicleCommercial, isTunnel, nTracks);
        RailWayParameters lWRailWay = railwayCnossos.evaluate(vehicleParameters, trackParameters);

        double[] lWRolling =  lWRailWay.getRailwaySourceList().get("ROLLING").getlW();
        for (int idFreq = 0; idFreq < 24; idFreq++) {
            // Compute sound powers per track meter
            lWRolling[idFreq] = 10 * Math.log10(Math.pow(10, (lWRolling[idFreq] + 10 * Math.log10(nBUnit) + deltaTDay) / 10));
            assertEquals(expectedValuesLWRolling[idFreq], lWRolling[idFreq], EPSILON_TEST1);
        }
    }

    @Test
    public void Test_Cnossos_Rail_emission_OC1() throws IOException {

        railwayCnossos.setVehicleDataFile("RailwayVehiclesCnossos.json");
        railwayCnossos.setTrainSetDataFile("RailwayTrainsets.json");
        railwayCnossos.setRailwayDataFile("RailwayEmissionCnossos.json");
        // Expected values
        double[] expectedValuesLWRolling = new double[]{48.5605583070706, 49.591094876553, 51.5763357483898, 56.4920337262433, 55.5830577481227, 55.4623526520535, 55.2207102517505, 56.4663370258577, 56.3912193484322, 56.7349538148708, 56.4837006351883, 59.9647735129824, 62.8744986704598, 62.6584506699844, 59.6990085689524, 57.3251971450722, 59.7649235057108, 61.1897948776294, 60.5615433617675, 58.7027221858109, 55.6685855421802, 49.378644576175, 48.0600152459358, 45.9195251325526};
        double[] expectedValuesLW_Traction_A = new double[]{49.8691001300806, 49.7691001300806, 49.6691001300806, 50.1691001300806, 47.0691001300806, 54.1691001300806, 50.7691001300806, 44.2691001300806, 46.8691001300806, 47.0691001300806, 45.6691001300806, 44.9691001300806, 43.4691001300806, 44.5691001300806, 41.5691001300806, 41.1691001300806, 38.9691001300806, 37.3691001300806, 36.4691001300806, 35.3691001300806, 31.7691001300806, 27.6691001300806, 22.4691001300806, 20.4691001300806};
        double[] expectedValuesLW_Traction_B = new double[]{-39.030899869572, -39.030899869572, -39.030899869572, -39.030899869572, -39.030899869572, -39.030899869572, -39.030899869572, -39.030899869572, -39.030899869572, -39.030899869572, -39.030899869572, -39.030899869572, -39.030899869572, -39.030899869572, -39.030899869572, -39.030899869572, -39.030899869572, -39.030899869572, -39.030899869572, -39.030899869572, -39.030899869572, -39.030899869572, -39.030899869572, -39.030899869572};
        double[][] expectedValues={expectedValuesLWRolling,expectedValuesLW_Traction_A,expectedValuesLW_Traction_B};

        String[] typeNoise = new String[] {"ROLLING", "TRACTIONA", "TRACTIONB"};

        // Initiate Train
        String vehCat = "SNCF2";
        double vehicleSpeed = 80;
        int rollingCondition = 0;
        double idlingTime = 0;
        double nBUnit = 2;
        double tDay = 1;
        double tEvening = 1;
        double tNight = 1;

        // Initiate Section Train
        int nTracks = 2;
        String trackTransfer = "SNCF5";
        String railRoughness = "SNCF1";
        String impactNoise = "";
        int curvature = 0;
        double vMaxInfra = 160;
        double vehicleCommercial = 120;
        boolean isTunnel = false;
        String bridgeTransfert = "";

        // Compute deltaT
        double vehiclePerHour = (1000 * vehicleSpeed); //for one vehicle
        double deltaL0 = 10 * Math.log10(vehiclePerHour * nTracks);
        double deltaTDay = 10 * Math.log10(tDay) - deltaL0;
        double deltaTEvening = 10 * Math.log10(tEvening) - deltaL0;
        double deltaTNight = 10 * Math.log10(tNight) - deltaL0;
        double[] deltaTimes = {deltaTDay, deltaTEvening, deltaTNight};

        // Compute
        RailwayVehicleCnossosParameters vehicleParameters = new RailwayVehicleCnossosParameters(vehCat, vehicleSpeed, vehiclePerHour, rollingCondition, idlingTime);
        vehicleParameters.setFileVersion("FR");
        RailwayTrackCnossosParameters trackParameters = new RailwayTrackCnossosParameters(vMaxInfra, trackTransfer, railRoughness,
                impactNoise, bridgeTransfert, curvature, vehicleCommercial, isTunnel, nTracks);
        RailWayParameters lWRailWay = railwayCnossos.evaluate(vehicleParameters, trackParameters);

        // Loop through time periods and sources
        for(int timeEvent=0;timeEvent<3;timeEvent++){
            double deltaTime = deltaTimes[timeEvent];
            for(int i=0;i<typeNoise.length;i++) {
                double[] lWextract =lWRailWay.getRailwaySourceList().get(typeNoise[i]).getlW();
                double[] lWCalculate = Utils.trainLWmperFreq(lWextract, nBUnit, deltaTime);
                // Compare with expected Values
                for (int idFreq = 0; idFreq < 24; idFreq++) {
                    assertEquals(expectedValues[i][idFreq], lWCalculate[idFreq], EPSILON_TEST1);
                }
            }
        }
    }

    @Test
    public void Test_Cnossos_Rail_emission_OC2() throws IOException {

        railwayCnossos.setVehicleDataFile("RailwayVehiclesCnossos.json");
        railwayCnossos.setTrainSetDataFile("RailwayTrainsets.json");
        railwayCnossos.setRailwayDataFile("RailwayEmissionCnossos.json");
        // Expected values
        double[] expectedValuesLWRolling = new double[]{43.8903627967019, 44.9655697489009, 48.9478577301374, 55.5479496503529, 55.4699076555030, 56.4112551136621, 57.9704698930737, 60.2216492989323, 61.6201352980830, 63.0726300511446, 63.4414710623726, 67.9470850371138, 72.2126730845647, 71.1272989535570, 68.1142891000406, 65.1061856218274, 65.2001156877479, 65.9588236417732, 65.2117259673999, 63.2782993972508, 59.9386370040542, 52.6037946949367, 50.7526799075511, 48.1468415469288};
        double[] expectedValuesLW_Traction_A = new double[]{49.8691001300806, 49.7691001300806, 49.6691001300806, 50.1691001300806, 47.0691001300806, 54.1691001300806, 50.7691001300806, 44.2691001300806, 46.8691001300806, 47.0691001300806, 45.6691001300806, 44.9691001300806, 43.4691001300806, 44.5691001300806, 41.5691001300806, 41.1691001300806, 38.9691001300806, 37.3691001300806, 36.4691001300806, 35.3691001300806, 31.7691001300806, 27.6691001300806, 22.4691001300806, 20.4691001300806};
        double[] expectedValuesLW_Traction_B = new double[]{-39.030899869572, -39.030899869572, -39.030899869572, -39.030899869572, -39.030899869572, -39.030899869572, -39.030899869572, -39.030899869572, -39.030899869572, -39.030899869572, -39.030899869572, -39.030899869572, -39.030899869572, -39.030899869572, -39.030899869572, -39.030899869572, -39.030899869572, -39.030899869572, -39.030899869572, -39.030899869572, -39.030899869572, -39.030899869572, -39.030899869572, -39.030899869572};
        double[][] expectedValues={expectedValuesLWRolling,expectedValuesLW_Traction_A,expectedValuesLW_Traction_B};

        String[] typeNoise = new String[] {"ROLLING", "TRACTIONA", "TRACTIONB"};

        // Initiate Train
        String vehCat = "SNCF2";
        double vehicleSpeed = 80;
        int rollingCondition = 0;
        double idlingTime = 0;
        double nBUnit = 2;
        double tDay = 1;
        double tEvening = 1;
        double tNight = 1;

        // Initiate Section Train
        int nTracks = 2;
        String trackTransfer = "SNCF7";
        String railRoughness = "SNCF2";
        String impactNoise = "SNCF1";
        int curvature = 0;
        double vMaxInfra = 160;
        double vehicleCommercial = 120;
        boolean isTunnel = false;
        String bridgeTransfert = "";


        // Compute deltaT
        double vehiclePerHour = (1000 * vehicleSpeed); //for one vehicle
        double deltaL0 = 10 * Math.log10(vehiclePerHour * nTracks);
        double deltaTDay = 10 * Math.log10(tDay) - deltaL0;
        double deltaTEvening = 10 * Math.log10(tEvening) - deltaL0;
        double deltaTNight = 10 * Math.log10(tNight) - deltaL0;
        double[] deltaTimes = {deltaTDay, deltaTEvening, deltaTNight};

        // Compute
        RailwayVehicleCnossosParameters vehicleParameters = new RailwayVehicleCnossosParameters(vehCat, vehicleSpeed, vehiclePerHour, rollingCondition, idlingTime);
        vehicleParameters.setFileVersion("EU");
        RailwayTrackCnossosParameters trackParameters = new RailwayTrackCnossosParameters(vMaxInfra, trackTransfer, railRoughness,
                impactNoise, bridgeTransfert, curvature, vehicleCommercial, isTunnel, nTracks);
        RailWayParameters lWRailWay = railwayCnossos.evaluate(vehicleParameters, trackParameters);

        // Loop through time periods and sources
        for(int timeEvent=0;timeEvent<3;timeEvent++){
            double deltaTime = deltaTimes[timeEvent];
            for(int i=0;i<typeNoise.length;i++) {
                double[] lWextract =lWRailWay.getRailwaySourceList().get(typeNoise[i]).getlW();
                double[] lWCalculate = Utils.trainLWmperFreq(lWextract, nBUnit, deltaTime);
                // Compare with expected Values
                for (int idFreq = 0; idFreq < 24; idFreq++) {
                    assertEquals(expectedValues[i][idFreq], lWCalculate[idFreq], EPSILON_TEST1);
                }
            }
        }
    }

    @Test
    public void Test_Cnossos_Rail_emission_OC3() throws IOException {

        railwayCnossos.setVehicleDataFile("RailwayVehiclesCnossos.json");
        railwayCnossos.setTrainSetDataFile("RailwayTrainsets.json");
        railwayCnossos.setRailwayDataFile("RailwayEmissionCnossos.json");

        // Expected values
        double[] expectedValuesLWRolling = new double[]{59.3823815386426, 59.7740042542256, 61.6645074704619, 66.5651015825184, 64.9236256151963, 63.9195646659437, 63.0633891427656, 63.1703959172873, 62.0842218312365, 61.5507094539991, 59.9458124597247, 62.0451549860138, 63.5063034095735, 61.62742572976, 57.591356100339, 54.8777141322954, 57.2745023554145, 58.7784762578773, 58.2320686591241, 56.3534564010822, 53.2240832593016, 46.6986552124813, 45.4591519061876, 43.3326357315674};
        double[] expectedValuesLW_Traction_A = new double[]{46.8588001734408, 46.7588001734407, 46.6588001734408, 47.1588001734408, 44.0588001734407, 51.1588001734408, 47.7588001734407, 41.2588001734407, 43.8588001734408, 44.0588001734407, 42.6588001734408, 41.9588001734407, 40.4588001734407, 41.5588001734407, 38.5588001734407, 38.1588001734408, 35.9588001734407, 34.3588001734408, 33.4588001734407, 32.3588001734408, 28.7588001734407, 24.6588001734408, 19.4588001734407, 17.4588001734407};
        double[] expectedValuesLW_Traction_B = new double[]{-42.0411998258644, -42.0411998258644, -42.0411998258644, -42.0411998258644, -42.0411998258644, -42.0411998258644, -42.0411998258644, -42.0411998258644, -42.0411998258644, -42.0411998258644, -42.0411998258644, -42.0411998258644, -42.0411998258644, -42.0411998258644, -42.0411998258644, -42.0411998258644, -42.0411998258644, -42.0411998258644, -42.0411998258644, -42.0411998258644, -42.0411998258644, -42.0411998258644, -42.0411998258644, -42.0411998258644};
        double[][] expectedValues={expectedValuesLWRolling,expectedValuesLW_Traction_A,expectedValuesLW_Traction_B};

        String[] typeNoise = new String[] {"ROLLING", "TRACTIONA", "TRACTIONB"};

        // Initiate Train
        String vehCat = "SNCF2";
        double vehicleSpeed = 80;
        int rollingCondition = 0;
        double idlingTime = 0;
        double nBUnit = 2;
        double tDay = 1;
        double tEvening = 1;
        double tNight = 1;

        // Initiate Section
        int nTracks = 4;
        String trackTransfer = "SNCF8";
        String railRoughness = "SNCF2";
        String impactNoise = "";
        int curvature = 0;
        double vMaxInfra = 160;
        double vehicleCommercial = 120;
        boolean isTunnel = false;
        String bridgeTransfert = "";

        // Compute deltaT
        double vehiclePerHour = (1000 * vehicleSpeed); //for one vehicle
        double deltaL0 = 10 * Math.log10(vehiclePerHour * nTracks);
        double deltaTDay = 10 * Math.log10(tDay) - deltaL0;
        double deltaTEvening = 10 * Math.log10(tEvening) - deltaL0;
        double deltaTNight = 10 * Math.log10(tNight) - deltaL0;
        double[] deltaTimes = {deltaTDay, deltaTEvening, deltaTNight};

        // Compute
        RailwayVehicleCnossosParameters vehicleParameters = new RailwayVehicleCnossosParameters(vehCat, vehicleSpeed, vehiclePerHour, rollingCondition, idlingTime);
        vehicleParameters.setFileVersion("FR");
        RailwayTrackCnossosParameters trackParameters = new RailwayTrackCnossosParameters(vMaxInfra, trackTransfer, railRoughness,
                impactNoise, bridgeTransfert, curvature, vehicleCommercial, isTunnel, nTracks);
        RailWayParameters lWRailWay = railwayCnossos.evaluate(vehicleParameters, trackParameters);

        // Loop through time periods and sources
        for(int timeEvent=0;timeEvent<3;timeEvent++){
            double deltaTime = deltaTimes[timeEvent];
            for(int i=0;i<typeNoise.length;i++) {
                double[] lWextract =lWRailWay.getRailwaySourceList().get(typeNoise[i]).getlW();
                double[] lWCalculate = Utils.trainLWmperFreq(lWextract, nBUnit, deltaTime);
                // Compare with expected Values
                for (int idFreq = 0; idFreq < 24; idFreq++) {
                    assertEquals(expectedValues[i][idFreq], lWCalculate[idFreq], EPSILON_TEST1);
                }
            }
        }
    }

    @Test
    public void Test_Cnossos_Rail_emission_OC4() throws IOException {

        railwayCnossos.setVehicleDataFile("RailwayVehiclesCnossos.json");
        railwayCnossos.setTrainSetDataFile("RailwayTrainsets.json");
        railwayCnossos.setRailwayDataFile("RailwayEmissionCnossos.json");
        // Expected values
        double[] expectedValuesLWRollingD = new double[]{44.5811582203502, 45.6116947898327, 47.5969356616694, 52.5126336395229, 51.6036576614023, 51.4829525653331, 51.2413101650301, 52.4869369391373, 52.4118192617118, 52.7555537281504, 52.5043005484679, 55.985373426262, 58.8950985837394, 58.679050583264, 55.7196084822321, 53.3457970583518, 55.7855234189905, 57.210394790909, 56.5821432750471, 54.7233220990906, 51.6891854554598, 45.3992444894546, 44.0806151592154, 41.9401250458322};
        double[] expectedValuesLWRollingE = new double[]{43.3317708542672, 44.3623074237497, 46.3475482955864, 51.2632462734399, 50.3542702953193, 50.2335651992501, 49.9919227989471, 51.2375495730543, 51.1624318956288, 51.5061663620674, 51.2549131823849, 54.735986060179, 57.6457112176564, 57.429663217181, 54.4702211161491, 52.0964096922688, 54.5361360529075, 55.961007424826, 55.3327559089641, 53.4739347330076, 50.4397980893768, 44.1498571233716, 42.8312277931324, 40.6907376797492};
        double[] expectedValuesLWRollingN = new double[]{42.5399583937909, 43.5704949632734, 45.5557358351102, 50.4714338129637, 49.562457834843, 49.4417527387739, 49.2001103384709, 50.445737112578, 50.3706194351526, 50.7143539015912, 50.4631007219087, 53.9441735997028, 56.8538987571802, 56.6378507567048, 53.6784086556728, 51.3045972317925, 53.7443235924312, 55.1691949643497, 54.5409434484879, 52.6821222725313, 49.6479856289006, 43.3580446628953, 42.0394153326562, 39.898925219273};

        double[] expectedValuesLW_Traction_A_D = new double[]{45.8897000433602, 45.7897000433602, 45.6897000433602, 46.1897000433602, 43.0897000433602, 50.1897000433602, 46.7897000433602, 40.2897000433602, 42.8897000433602, 43.0897000433602, 41.6897000433602, 40.9897000433602, 39.4897000433602, 40.5897000433602, 37.5897000433602, 37.1897000433602, 34.9897000433602, 33.3897000433602, 32.4897000433602, 31.3897000433602, 27.7897000433602, 23.6897000433602, 18.4897000433602, 16.4897000433602};
        double[] expectedValuesLW_Traction_A_E = new double[]{44.6403126772772, 44.5403126772772, 44.4403126772772, 44.9403126772772, 41.8403126772772, 48.9403126772772, 45.5403126772772, 39.0403126772772, 41.6403126772772, 41.8403126772772, 40.4403126772772, 39.7403126772772, 38.2403126772772, 39.3403126772772, 36.3403126772772, 35.9403126772772, 33.7403126772772, 32.1403126772772, 31.2403126772772, 30.1403126772772, 26.5403126772772, 22.4403126772772, 17.2403126772772, 15.2403126772772};
        double[] expectedValuesLW_Traction_A_N = new double[]{43.8485002168009, 43.7485002168009, 43.6485002168009, 44.1485002168009, 41.0485002168009, 48.1485002168009, 44.7485002168009, 38.2485002168009, 40.8485002168009, 41.0485002168009, 39.6485002168009, 38.9485002168009, 37.4485002168009, 38.5485002168009, 35.5485002168009, 35.1485002168009, 32.9485002168009, 31.3485002168009, 30.4485002168009, 29.3485002168009, 25.7485002168009, 21.6485002168009, 16.4485002168009, 14.4485002168009};

        double[] expectedValuesLW_Traction_B_D = new double[]{-43.0102999557712, -43.0102999557712, -43.0102999557712, -43.0102999557712, -43.0102999557712, -43.0102999557712, -43.0102999557712, -43.0102999557712, -43.0102999557712, -43.0102999557712, -43.0102999557712, -43.0102999557712, -43.0102999557712, -43.0102999557712, -43.0102999557712, -43.0102999557712, -43.0102999557712, -43.0102999557712, -43.0102999557712, -43.0102999557712, -43.0102999557712, -43.0102999557712, -43.0102999557712, -43.0102999557712};
        double[] expectedValuesLW_Traction_B_E = new double[]{-44.2596873215647, -44.2596873215647, -44.2596873215647, -44.2596873215647, -44.2596873215647, -44.2596873215647, -44.2596873215647, -44.2596873215647, -44.2596873215647, -44.2596873215647, -44.2596873215647, -44.2596873215647, -44.2596873215647, -44.2596873215647, -44.2596873215647, -44.2596873215647, -44.2596873215647, -44.2596873215647, -44.2596873215647, -44.2596873215647, -44.2596873215647, -44.2596873215647, -44.2596873215647, -44.2596873215647};
        double[] expectedValuesLW_Traction_B_N = new double[]{-45.0514997818093, -45.0514997818093, -45.0514997818093, -45.0514997818093, -45.0514997818093, -45.0514997818093, -45.0514997818093, -45.0514997818093, -45.0514997818093, -45.0514997818093, -45.0514997818093, -45.0514997818093, -45.0514997818093, -45.0514997818093, -45.0514997818093, -45.0514997818093, -45.0514997818093, -45.0514997818093, -45.0514997818093, -45.0514997818093, -45.0514997818093, -45.0514997818093, -45.0514997818093, -45.0514997818093};
        double[][] expectedValuesLWRollingEvent = {expectedValuesLWRollingD,expectedValuesLWRollingE,expectedValuesLWRollingN};
        double[][] expectedValuesLW_Traction_AEvent = {expectedValuesLW_Traction_A_D,expectedValuesLW_Traction_A_E,expectedValuesLW_Traction_A_N};
        double[][] expectedValuesLW_Traction_BEvent = {expectedValuesLW_Traction_B_D,expectedValuesLW_Traction_B_E,expectedValuesLW_Traction_B_N};
        String[] typeNoise = new String[] {"ROLLING", "TRACTIONA", "TRACTIONB"};

        String vehCat = "SNCF2";
        double vehicleSpeed = 80;
        int rollingCondition = 0;
        double idlingTime = 0;
        double nBUnit = 2;
        double tDay = 0.4;
        double tEvening = 0.3;
        double tNight = 0.25;

        int nTracks = 2;
        String trackTransfer = "SNCF5";
        String railRoughness = "SNCF1";
        String impactNoise = "";
        int curvature = 0;
        double vMaxInfra = 160;
        double vehicleCommercial = 120;
        boolean isTunnel = false;
        String bridgeTransfert = "";

        // Compute deltaT
        double vehiclePerHour = (1000 * vehicleSpeed); //for one vehicle
        double deltaL0 = 10 * Math.log10(vehiclePerHour * nTracks);
        double deltaTDay = 10 * Math.log10(tDay) - deltaL0;
        double deltaTEvening = 10 * Math.log10(tEvening) - deltaL0;
        double deltaTNight = 10 * Math.log10(tNight) - deltaL0;
        double[] deltaTimes = {deltaTDay, deltaTEvening, deltaTNight};

        // Compute
        RailwayVehicleCnossosParameters vehicleParameters = new RailwayVehicleCnossosParameters(vehCat, vehicleSpeed, vehiclePerHour, rollingCondition, idlingTime);
        vehicleParameters.setFileVersion("FR");
        RailwayTrackCnossosParameters trackParameters = new RailwayTrackCnossosParameters(vMaxInfra, trackTransfer, railRoughness,
                impactNoise, bridgeTransfert, curvature, vehicleCommercial, isTunnel, nTracks);
        RailWayParameters lWRailWay = railwayCnossos.evaluate(vehicleParameters, trackParameters);

        for(int timeEvent=0;timeEvent<3;timeEvent++){
            double[] expectedValuesLWRolling = expectedValuesLWRollingEvent[timeEvent];
            double[] expectedValuesLW_Traction_A = expectedValuesLW_Traction_AEvent[timeEvent];
            double[] expectedValuesLW_Traction_B = expectedValuesLW_Traction_BEvent[timeEvent];
            double[][] expectedValues={expectedValuesLWRolling,expectedValuesLW_Traction_A,expectedValuesLW_Traction_B};
            // Loop through time periods and sources
            double deltaTime = deltaTimes[timeEvent];
            for(int i=0;i<typeNoise.length;i++) {
                double[] lWextract =lWRailWay.getRailwaySourceList().get(typeNoise[i]).getlW();
                double[] lWCalculate = Utils.trainLWmperFreq(lWextract, nBUnit, deltaTime);
                // Compare with expected Values
                for (int idFreq = 0; idFreq < 24; idFreq++) {
                    assertEquals(expectedValues[i][idFreq], lWCalculate[idFreq], EPSILON_TEST1);
                    assertEquals(expectedValues[i][idFreq], lWCalculate[idFreq], EPSILON_TEST1);
                    assertEquals(expectedValues[i][idFreq], lWCalculate[idFreq], EPSILON_TEST1);
                }
            }
        }
    }

    @Test
    public void Test_Cnossos_Rail_emission_OC5() throws IOException {
        railwayCnossos.setVehicleDataFile("RailwayVehiclesCnossos.json");
        railwayCnossos.setTrainSetDataFile("RailwayTrainsets.json");
        railwayCnossos.setRailwayDataFile("RailwayEmissionCnossos.json");
        // Expected values
        double[] expectedValuesLWRollingD = new double[]{47.1552955205404, 48.8498299106887, 52.6506665062211, 59.9189540729727, 57.9682560825282, 58.5872885355725, 59.0528160959685, 60.1904875304058, 60.6442541026117, 62.4955801250664, 64.9184365575419, 70.5236596616762, 75.9091586312107, 76.6780384718047, 74.8656580571925, 71.8258438346925, 69.0422555458139, 66.2590037381391, 64.4635730861252, 62.3174294364882, 58.0523015636309, 51.1818941714616, 49.4692864131497, 47.5870164960235};
        double[] expectedValuesLWRollingE = new double[]{46.7153189292102, 48.5400035435940, 52.5625340892052, 60.0787091329295, 57.9923893388288, 58.6495173688799, 59.0916185428417, 60.1979886666328, 60.6185205324881, 62.4960038970257, 64.9683137433641, 70.5625482161490, 75.9313127158166, 76.6869876714216, 74.8713872507045, 71.8271267251379, 69.0163596754784, 66.1966324248387, 64.3988216929349, 62.2298468109704, 57.9544897520346, 51.0604922061408, 49.3019210916908, 47.4515242894244};
        double[] expectedValuesLWRollingN = new double[]{46.1270508967803, 48.0388064828929, 51.9977848913093, 59.7778707051652, 57.4505710153709, 58.0747874408452, 58.2265981950651, 59.2354414276101, 59.2675554683469, 60.7056375004388, 62.8199452089267, 67.8798770364391, 72.7517670066939, 73.2280095787096, 71.3038487930857, 68.2530122348682, 65.6895763573932, 63.6625773432251, 62.3175814829550, 60.0794037396615, 56.4441459388305, 49.9352912430575, 48.0608827756958, 46.1859326090793};

        double[] expectedValuesLW_Traction_A_D = new double[]{46.6113350513868, 46.5361930551616, 46.4507560297314, 46.4615638226975, 43.7430615177986, 50.3108176641904, 47.0669699562295, 41.9733820154675, 44.9476552863602, 44.0601109307387, 43.5845906890585, 42.5291935606719, 44.0678692086462, 42.2820604493695, 39.3273037341639, 38.7228940509159, 37.7014563451550, 35.0584081257409, 34.9065665976502, 32.1860323878995, 28.9788221314718, 24.6576825124615, 19.3206918485612, 17.4371753071292};
        double[] expectedValuesLW_Traction_A_E = new double[]{45.8328681049925, 45.7862346546680, 45.7429051220906, 45.3887520516725, 42.8767932132583, 49.1270860066919, 45.9523201972128, 41.2845923821496, 44.2721133413950, 43.2015176915916, 42.9875064075318, 41.9345847780754, 43.7642442442831, 41.6353141126725, 38.7319900260274, 37.9848318047791, 37.2510674836558, 34.3066693732319, 34.2589449165509, 31.1934631044681, 28.0984026857766, 23.7802040911827, 18.4668791427740, 16.6411101334843};
        double[] expectedValuesLW_Traction_A_N = new double[]{46.0848410660751, 46.1332009230439, 46.2608016902272, 44.9756706211064, 42.8060094745255, 48.4199531690002, 45.2738703819419, 40.3948530934846, 42.8148965285004, 42.5567543659976, 42.3409101395776, 41.8331316056441, 41.8487195283546, 40.9996698539350, 38.3337368784949, 37.0354784138840, 36.3931579683877, 33.0052878990180, 32.3770485393350, 30.0457096633810, 26.8475690712121, 23.0216616855918, 18.1249028285137, 16.4062831110709};

        double[] expectedValuesLW_Traction_B_D = new double[]{28.1206003941747, 27.4206004782821, 24.7206009653633, 22.9206015056726, 21.5206021113937, 22.6206016195594, 24.0206011493702, 28.2206003832282, 28.7206003321217, 23.6206012686259, 27.6206004528527, 25.1206008727914, 23.6206012686259, 24.4206010406076, 23.4206013325014, 22.3206017415914, 21.0206023796041, 20.0206030181980, 18.9206039131889, 15.1206095083875, 12.9206158371834, 11.0206245764616, 5.12069586340405, 3.82072934593712};
        double[] expectedValuesLW_Traction_B_E = new double[]{29.8815127708764, 29.1815128175810, 26.4815130880562, 24.6815133880888, 23.2815137244444, 24.3815134513299, 25.7815131902348, 29.9815127647978, 30.4815127364185, 25.3815132564572, 29.3815128034602, 26.8815130366512, 25.3815132564572, 26.1815131298392, 25.1815132919272, 24.0815135190939, 22.7815138733811, 21.7815142279909, 20.6815147249775, 16.8815178319809, 14.6815213463517, 12.7815261992633, 6.88156578498707, 5.58158437797714};
        double[] expectedValuesLW_Traction_B_N = new double[]{33.5612804391897, 32.8612804536025, 30.1612805370699, 28.3612806296585, 26.9612807334563, 28.0612806491744, 29.4612805686017, 33.6612804373138, 34.1612804285561, 29.0612805890376, 33.0612804492449, 30.5612805212065, 29.0612805890376, 29.8612805499639, 28.8612805999835, 27.7612806700861, 26.4612807794175, 25.4612808888484, 24.3612810422162, 20.5612820010234, 18.3612830855430, 16.4612845831314, 10.5612967991650, 9.26130253693161};
        double[][] expectedValuesLWRollingEvent = {expectedValuesLWRollingD,expectedValuesLWRollingE,expectedValuesLWRollingN};
        double[][] expectedValuesLW_Traction_AEvent = {expectedValuesLW_Traction_A_D,expectedValuesLW_Traction_A_E,expectedValuesLW_Traction_A_N};
        double[][] expectedValuesLW_Traction_BEvent = {expectedValuesLW_Traction_B_D,expectedValuesLW_Traction_B_E,expectedValuesLW_Traction_B_N};

        // Train data: vehCat, vehicleSpeed, rollingCondition, idlingTime, nBUnit, tDay, tEvening, tNight
        String[] vehCats = {"SNCF2", "SNCF6", "SNCF73", "SNCF8", "SNCF69"};
        double[] vehicleSpeeds = {80, 120, 120, 100, 100};
        int[] rollingConditions = {0, 0, 0, 0, 0};
        double[] idlingTimes = {0, 0, 0, 0, 0};
        double[] nBUnits = {2, 1, 9, 1, 4};
        double[] tDays = {0.4, 0.5, 0.5, 0.2, 0.2};
        double[] tEvenings = {0.3, 0.5, 0.5, 0.3, 0.3};
        double[] tNights = {0.25, 0.2, 0.2, 0.7, 0.7};

        // Section data
        int nTracks = 2;
        String trackTransfer = "SNCF7";
        String railRoughness = "SNCF1";
        String impactNoise = "";
        int curvature = 0;
        double vMaxInfra = 160;
        double vehicleCommercial = 120;
        boolean isTunnel = false;
        String bridgeTransfert = "";

        RailwayTrackCnossosParameters trackParameters = new RailwayTrackCnossosParameters(vMaxInfra, trackTransfer, railRoughness,
                impactNoise, bridgeTransfert, curvature, vehicleCommercial, isTunnel, nTracks);

        RailWayParameters[] lWRailWays = new RailWayParameters[vehCats.length];
        double[] rolling = new double[24];
        double[]traction_A = new double[24];
        double[] traction_B = new double[24];

        double[][] lWRolling = new double[vehCats.length][24];
        double[][] lWTraction_A= new double[vehCats.length][24];
        double[][] lWTraction_B = new double[vehCats.length][24];
        double[] LWRollingTotal = new double[24];
        double[] LWTraction_ATotal = new double[24];
        double[] LWTraction_BTotal = new double[24];

        for (int timeEvent = 0; timeEvent < 3; timeEvent++) {
            double[] expectedValuesLWRolling = expectedValuesLWRollingEvent[timeEvent];
            double[] expectedValuesLW_Traction_A = expectedValuesLW_Traction_AEvent[timeEvent];
            double[] expectedValuesLW_Traction_B = expectedValuesLW_Traction_BEvent[timeEvent];

            for (int i = 0; i < vehCats.length; i++) {
                double vehiclePerHour = 1000 * vehicleSpeeds[i];
                double deltaL0 = 10 * Math.log10(vehiclePerHour * nTracks);
                double deltaTDay = 10 * Math.log10(tDays[i]) - deltaL0;
                double deltaTEvening = 10 * Math.log10(tEvenings[i]) - deltaL0;
                double deltaTNight = 10 * Math.log10(tNights[i]) - deltaL0;
                double deltaTime=0;
                // Precompute delta times in an array
                double[] deltaTimes = {deltaTDay, deltaTEvening, deltaTNight};

                RailwayVehicleCnossosParameters vehicleParameters = new RailwayVehicleCnossosParameters(
                        vehCats[i], vehicleSpeeds[i], vehiclePerHour, rollingConditions[i], idlingTimes[i]);
                lWRailWays[i] = railwayCnossos.evaluate(vehicleParameters, trackParameters);

                rolling=lWRailWays[i].getRailwaySourceList().get("ROLLING").getlW();
                traction_A=lWRailWays[i].getRailwaySourceList().get("TRACTIONA").getlW();
                traction_B=lWRailWays[i].getRailwaySourceList().get("TRACTIONB").getlW();

                // Loop through time periods and sources
                deltaTime = deltaTimes[timeEvent];

                // Batch process the sources
                lWRolling[i] = Utils.trainLWmperFreq(rolling, nBUnits[i], deltaTime);
                lWTraction_A[i] = Utils.trainLWmperFreq(traction_A, nBUnits[i], deltaTime);
                lWTraction_B[i] = Utils.trainLWmperFreq(traction_B, nBUnits[i], deltaTime);
            }

            // Summing results for each frequency and Compare with expected Values
            for (int idFreq = 0; idFreq < 24; idFreq++) {
                LWRollingTotal[idFreq] = Utils.sumDb5(lWRolling[0][idFreq], lWRolling[1][idFreq], lWRolling[2][idFreq], lWRolling[3][idFreq], lWRolling[4][idFreq]);
                assertEquals(expectedValuesLWRolling[idFreq], LWRollingTotal[idFreq], EPSILON_TEST1);

                LWTraction_ATotal[idFreq] = Utils.sumDb5(lWTraction_A[0][idFreq], lWTraction_A[1][idFreq], lWTraction_A[2][idFreq], lWTraction_A[3][idFreq], lWTraction_A[4][idFreq]);
                assertEquals(expectedValuesLW_Traction_A[idFreq], LWTraction_ATotal[idFreq], EPSILON_TEST1);

                LWTraction_BTotal[idFreq] = Utils.sumDb5(lWTraction_B[0][idFreq], lWTraction_B[1][idFreq], lWTraction_B[2][idFreq], lWTraction_B[3][idFreq], lWTraction_B[4][idFreq]);
                assertEquals(expectedValuesLW_Traction_B[idFreq], LWTraction_BTotal[idFreq], EPSILON_TEST1);
            }
        }
    }

    @Test
    public void Test_Cnossos_Rail_emission_OC6() throws IOException {

        railwayCnossos.setVehicleDataFile("RailwayVehiclesCnossos.json");
        railwayCnossos.setTrainSetDataFile("RailwayTrainsets.json");
        railwayCnossos.setRailwayDataFile("RailwayEmissionCnossos.json");

        // Expected values
        double[] expectedValues = new double[]{-140, -140, -140, -140, -140, -140, -140, -140, -140, -140, -140, -140, -140, -140, -140, -140, -140, -140, -140, -140, -140, -140, -140, -140};

        String vehCat = "SNCF2";
        double vehicleSpeed = 80;
        int rollingCondition = 0;
        double idlingTime = 0;
        double nBUnit = 2;
        double tDay = 0.4;
        double tEvening = 0.3;
        double tNight = 0.25;

        int nTracks = 2;
        String trackTransfer = "SNCF5";
        String railRoughness = "SNCF1";
        String impactNoise = "SNCF1";
        int curvature = 0;
        double vMaxInfra = 160;
        double vehicleCommercial = 120;
        boolean isTunnel = true;
        String bridgeTransfert = "";

        // Compute deltaT
        double vehiclePerHour = (1000 * vehicleSpeed); //for one vehicle
        double deltaL0 = 10 * Math.log10(vehiclePerHour * nTracks);
        double deltaTDay = 10 * Math.log10(tDay) - deltaL0;
        double deltaTEvening = 10 * Math.log10(tEvening) - deltaL0;
        double deltaTNight = 10 * Math.log10(tNight) - deltaL0;

        // Compute
        RailwayVehicleCnossosParameters vehicleParameters = new RailwayVehicleCnossosParameters(vehCat, vehicleSpeed, vehiclePerHour, rollingCondition, idlingTime);
        vehicleParameters.setFileVersion("FR");
        RailwayTrackCnossosParameters trackParameters = new RailwayTrackCnossosParameters(vMaxInfra, trackTransfer, railRoughness,
                impactNoise, bridgeTransfert, curvature, vehicleCommercial, isTunnel, nTracks);
        RailWayParameters lWRailWay = railwayCnossos.evaluate(vehicleParameters, trackParameters);
        assertTrue(lWRailWay.railwaySourceList.isEmpty());

    }

    @Test
    public void Test_Cnossos_Rail_emission_OC7() throws IOException {

        railwayCnossos.setVehicleDataFile("RailwayVehiclesCnossos.json");
        railwayCnossos.setTrainSetDataFile("RailwayTrainsets.json");
        railwayCnossos.setRailwayDataFile("RailwayEmissionCnossos.json");
        // Expected values
        double[] expectedValuesLWRollingD = new double[]{33.6733596010837, 34.95169576625, 38.2539731975929, 44.1801059537931, 42.888610835611, 44.0148743871629, 45.6800277990472, 47.6677743937925, 48.7556304666653, 51.3814838437463, 52.4049926613164, 57.631720998909, 63.3357285948357, 66.1337582772167, 66.4000139556384, 66.2606389650649, 67.9407445637443, 68.7526472395718, 67.7497360005367, 64.0167245325835, 58.7017301999714, 52.2571748232612, 52.5279874725351, 50.9834474448221};
        double[] expectedValuesLWRollingE = new double[]{32.4239722350007, 33.702308400167, 37.0045858315099, 42.9307185877101, 41.639223469528, 42.7654870210799, 44.4306404329642, 46.4183870277095, 47.5062431005823, 50.1320964776633, 51.1556052952334, 56.382333632826, 62.0863412287527, 64.8843709111337, 65.1506265895554, 65.0112515989819, 66.6913571976613, 67.5032598734888, 66.5003486344537, 62.7673371665005, 57.4523428338884, 51.0077874571782, 51.2786001064521, 49.7340600787391};
        double[] expectedValuesLWRollingN = new double[]{31.6321597745245, 32.9104959396908, 36.2127733710337, 42.1389061272339, 40.8474110090518, 41.9736745606036, 43.638827972488, 45.6265745672333, 46.714430640106, 49.340284017187, 50.3637928347571, 55.5905211723497, 61.2945287682765, 64.0925584506574, 64.3588141290791, 64.2194391385057, 65.899544737185, 66.7114474130125, 65.7085361739774, 61.9755247060243, 56.6605303734121, 50.2159749967019, 50.4867876459759, 48.9422476182628};

        double[] expectedValuesLW_Traction_A_D = new double[]{40.149387366083, 40.049387366083, 39.949387366083, 40.449387366083, 37.349387366083, 44.449387366083, 41.049387366083, 34.549387366083, 37.149387366083, 37.349387366083, 35.949387366083, 35.249387366083, 33.749387366083, 34.849387366083, 31.849387366083, 31.449387366083, 29.249387366083, 27.649387366083, 26.749387366083, 25.649387366083, 22.049387366083, 17.949387366083, 12.749387366083, 10.749387366083};
        double[] expectedValuesLW_Traction_A_E = new double[]{38.9, 38.8, 38.7, 39.2, 36.1, 43.2, 39.8, 33.3, 35.9, 36.1, 34.7, 34, 32.5, 33.6, 30.6, 30.2, 28, 26.4, 25.5, 24.4, 20.8, 16.7, 11.5, 9.50000000000001};
        double[] expectedValuesLW_Traction_A_N = new double[]{38.1081875395238, 38.0081875395237, 37.9081875395238, 38.4081875395238, 35.3081875395237, 42.4081875395238, 39.0081875395237, 32.5081875395237, 35.1081875395238, 35.3081875395237, 33.9081875395238, 33.2081875395237, 31.7081875395237, 32.8081875395237, 29.8081875395237, 29.4081875395238, 27.2081875395237, 25.6081875395238, 24.7081875395237, 23.6081875395238, 20.0081875395237, 15.9081875395238, 10.7081875395238, 8.70818753952375};

        double[] expectedValuesLW_Traction_B_D = new double[]{-48.7506126306598, -48.7506126306598, -48.7506126306598, -48.7506126306598, -48.7506126306598, -48.7506126306598, -48.7506126306598, -48.7506126306598, -48.7506126306598, -48.7506126306598, -48.7506126306598, -48.7506126306598, -48.7506126306598, -48.7506126306598, -48.7506126306598, -48.7506126306598, -48.7506126306598, -48.7506126306598, -48.7506126306598, -48.7506126306598, -48.7506126306598, -48.7506126306598, -48.7506126306598, -48.7506126306598};
        double[] expectedValuesLW_Traction_B_E = new double[]{-49.9999999956571, -49.9999999956571, -49.9999999956571, -49.9999999956571, -49.9999999956571, -49.9999999956571, -49.9999999956571, -49.9999999956571, -49.9999999956571, -49.9999999956571, -49.9999999956571, -49.9999999956571, -49.9999999956571, -49.9999999956571, -49.9999999956571, -49.9999999956571, -49.9999999956571, -49.9999999956571, -49.9999999956571, -49.9999999956571, -49.9999999956571, -49.9999999956571, -49.9999999956571, -49.9999999956571};
        double[] expectedValuesLW_Traction_B_N = new double[]{-50.7918124552647, -50.7918124552647, -50.7918124552647, -50.7918124552647, -50.7918124552647, -50.7918124552647, -50.7918124552647, -50.7918124552647, -50.7918124552647, -50.7918124552647, -50.7918124552647, -50.7918124552647, -50.7918124552647, -50.7918124552647, -50.7918124552647, -50.7918124552647, -50.7918124552647, -50.7918124552647, -50.7918124552647, -50.7918124552647, -50.7918124552647, -50.7918124552647, -50.7918124552647, -50.7918124552647};

        double[] expectedValuesLW_Aero_A_D = new double[]{52.449387366083, 53.649387366083, 52.149387366083, 52.449387366083, 51.649387366083, 52.049387366083, 54.649387366083, 57.349387366083, 58.049387366083, 58.349387366083, 59.149387366083, 57.549387366083, 41.049387366083, 38.449387366083, 35.549387366083, 32.449387366083, 28.849387366083, 26.249387366083, 20.049387366083, -19.5506126339131, -62.7506125520996, -62.650612553962, -64.4506125129002, -64.5506125100814};
        double[] expectedValuesLW_Aero_A_E = new double[]{51.2, 52.4, 50.9, 51.2, 50.4, 50.8, 53.4, 56.1, 56.8, 57.1, 57.9, 56.3, 39.8, 37.2, 34.3, 31.2, 27.6, 25, 18.8, -20.7999999999948, -63.9999998909102, -63.8999998933933, -65.6999998386443, -65.7999998348859};
        double[] expectedValuesLW_Aero_A_N = new double[]{50.4081875395238, 51.6081875395238, 50.1081875395238, 50.4081875395238, 49.6081875395238, 50.0081875395237, 52.6081875395238, 55.3081875395237, 56.0081875395237, 56.3081875395237, 57.1081875395238, 55.5081875395237, 39.0081875395237, 36.4081875395238, 33.5081875395237, 30.4081875395238, 26.8081875395237, 24.2081875395237, 18.0081875395237, -21.59181246047, -64.7918123295684, -64.6918123325483, -66.4918122668494, -66.5918122623393};

        double[] expectedValuesLW_Aero_B_D = new double[]{61.449387366083, 62.549387366083, 63.849387366083, 64.949387366083, 63.949387366083, 62.349387366083, 62.349387366083, 61.449387366083, 62.049387366083, 62.349387366083, 62.249387366083, 60.649387366083, 58.549387366083, 57.349387366083, 51.849387366083, 48.949387366083, 42.849387366083, 16.349387366083, -34.9506126337812, -56.5506126142904, -56.3506126151737, -55.7506126175923, -61.7506125689271, -62.4506125575606};
        double[] expectedValuesLW_Aero_B_E = new double[]{60.2, 61.3, 62.6, 63.7, 62.7, 61.1, 61.1, 60.2, 60.8, 61.1, 61, 59.4, 57.3, 56.1, 50.6, 47.7, 41.6, 15.1, -36.199999999819, -57.7999999738312, -57.599999975009, -56.9999999782337, -62.9999999133469, -63.6999998981914};
        double[] expectedValuesLW_Aero_B_N = new double[]{59.4081875395238, 60.5081875395237, 61.8081875395237, 62.9081875395238, 61.9081875395238, 60.3081875395237, 60.3081875395237, 59.4081875395238, 60.0081875395237, 60.3081875395237, 60.2081875395237, 58.6081875395238, 56.5081875395237, 55.3081875395237, 49.8081875395237, 46.9081875395238, 40.8081875395237, 14.3081875395237, -36.991812460259, -58.5918124290736, -58.391812430487, -57.7918124343567, -63.7918123564925, -64.491812338306};

        double[][] expectedValuesLWRollingEvent = {expectedValuesLWRollingD,expectedValuesLWRollingE,expectedValuesLWRollingN};
        double[][] expectedValuesLW_Traction_AEvent = {expectedValuesLW_Traction_A_D,expectedValuesLW_Traction_A_E,expectedValuesLW_Traction_A_N};
        double[][] expectedValuesLW_Traction_BEvent = {expectedValuesLW_Traction_B_D,expectedValuesLW_Traction_B_E,expectedValuesLW_Traction_B_N};
        double[][] expectedValuesLW_Aero_AEvent = {expectedValuesLW_Aero_A_D,expectedValuesLW_Aero_A_E,expectedValuesLW_Aero_A_N};
        double[][] expectedValuesLW_Aero_BEvent = {expectedValuesLW_Aero_B_D, expectedValuesLW_Aero_B_E,expectedValuesLW_Aero_B_N };

        String[] typeNoise = new String[] {"ROLLING", "TRACTIONA", "TRACTIONB", "AERODYNAMICA", "AERODYNAMICB"};

        // Initiate train parameters
        String vehCat = "SNCF2";
        double vehicleSpeed = 300;
        int rollingCondition = 0;
        double idlingTime = 0;
        double nBUnit = 2;
        double tDay = 0.4;
        double tEvening = 0.3;
        double tNight = 0.25;

        // Initiate ection parameters
        int nTracks = 2;
        String trackTransfer = "SNCF5";
        String railRoughness = "SNCF2";
        String impactNoise = "";
        int curvature = 0;
        double vMaxInfra = 350;
        double vehicleCommercial = 300;
        boolean isTunnel = false;
        String bridgeTransfert = "";

        // Compute deltaT
        double vehiclePerHour = (1000 * vehicleSpeed); //for one vehicle
        double deltaL0 = 10 * Math.log10(vehiclePerHour * nTracks);
        double deltaTDay = 10 * Math.log10(tDay) - deltaL0;
        double deltaTEvening = 10 * Math.log10(tEvening) - deltaL0;
        double deltaTNight = 10 * Math.log10(tNight) - deltaL0;
        double[] deltaTimes = {deltaTDay, deltaTEvening, deltaTNight};


        // Compute
        RailwayVehicleCnossosParameters vehicleParameters = new RailwayVehicleCnossosParameters(vehCat, vehicleSpeed, vehiclePerHour, rollingCondition, idlingTime);
        vehicleParameters.setFileVersion("FR");
        RailwayTrackCnossosParameters trackParameters = new RailwayTrackCnossosParameters(vMaxInfra, trackTransfer, railRoughness,
                impactNoise, bridgeTransfert, curvature, vehicleCommercial, isTunnel, nTracks);
        RailWayParameters lWRailWay = railwayCnossos.evaluate(vehicleParameters, trackParameters);
        // Loop through time event and sources
        for(int timeEvent=0;timeEvent<3;timeEvent++){
            double[] expectedValuesLWRolling = expectedValuesLWRollingEvent[timeEvent];
            double[] expectedValuesLW_Traction_A = expectedValuesLW_Traction_AEvent[timeEvent];
            double[] expectedValuesLW_Traction_B = expectedValuesLW_Traction_BEvent[timeEvent];
            double[] expectedValuesLW_Aero_A = expectedValuesLW_Aero_AEvent[timeEvent];
            double[] expectedValuesLW_Aero_B = expectedValuesLW_Aero_BEvent[timeEvent];
            double[][] expectedValues={expectedValuesLWRolling,expectedValuesLW_Traction_A,expectedValuesLW_Traction_B,expectedValuesLW_Aero_A,expectedValuesLW_Aero_B};

            double deltaTime = deltaTimes[timeEvent];
            for(int i=0;i<typeNoise.length;i++) {
                double[] lWextract =lWRailWay.getRailwaySourceList().get(typeNoise[i]).getlW();
                double[] lWCalculate = Utils.trainLWmperFreq(lWextract, nBUnit, deltaTime);
                // Compare with expected Values
                for (int idFreq = 0; idFreq < 24; idFreq++) {
                    assertEquals(expectedValues[i][idFreq], lWCalculate[idFreq], EPSILON_TEST1);
                    assertEquals(expectedValues[i][idFreq], lWCalculate[idFreq], EPSILON_TEST1);
                    assertEquals(expectedValues[i][idFreq], lWCalculate[idFreq], EPSILON_TEST1);
                }
            }
        }
    }

    @Test
    public void Test_Cnossos_Rail_Impact_Noise() throws IOException {
        railwayCnossos.setRailwayDataFile("RailwayEmissionCnossos.json");

        double joinDensity = railwayCnossos.getJoinDensity("EU1");
        assertEquals(1.0, joinDensity, EPSILON_TEST1);

        joinDensity = railwayCnossos.getJoinDensity("NL_BB3_M2");
        assertEquals(3.33, joinDensity,EPSILON_TEST1);

    }

    @Test
    public void Test_Cnossos_Rail_Emission_Impact_Noise() throws IOException {
        railwayCnossos.setRailwayDataFile("RailwayEmissionCnossos.json");

        double impactNoise = railwayCnossos.getImpactNoise("NL_BB3_M2",9);
        assertEquals(20.2244423, impactNoise, EPSILON_TEST1);

        impactNoise = railwayCnossos.getImpactNoise("NL_BB3_M4", 9);
        assertEquals(25, impactNoise, EPSILON_TEST1);
    }

    @Test
    public void Test_Impact_Noise_Not_Below_Minimum_Speed() throws IOException {
        // Directive 2002/49/EC, Annex II, section 2.3.2: no impact noise in track sections with a speed below 50 km/h
        // (30 km/h for trams and light metro); from the minimum speed the joints of NL_BB3_M2 raise the rolling noise.
        railwayCnossos.setVehicleDataFile("RailwayVehiclesCnossos.json");
        railwayCnossos.setTrainSetDataFile("RailwayTrainsets.json");
        railwayCnossos.setRailwayDataFile("RailwayEmissionCnossos.json");
        assertImpactNoise("NL_CAT1", 50, new double[] {40, 80});
        assertImpactNoise("NL_CAT10", 30, new double[] {20, 40});
    }

    private void assertImpactNoise(String vehicle, double minimumSpeed, double[] speeds) throws IOException {
        for (double speed : speeds) {
            double[] plain = rolling(vehicle, speed, "");
            double[] jointed = rolling(vehicle, speed, "NL_BB3_M2");
            double largest = 0;
            for (int idFreq = 0; idFreq < 24; idFreq++) {
                largest = Math.max(largest, jointed[idFreq] - plain[idFreq]);
            }
            if (speed < minimumSpeed) {
                assertEquals(0, largest, EPSILON_TEST1, vehicle + " speed " + speed);
            } else {
                assertTrue(largest > 1, vehicle + " speed " + speed);
            }
        }
    }

    private double[] rolling(String vehicle, double speed, String impact) throws IOException {
        RailwayVehicleCnossosParameters vehicleParameters = new RailwayVehicleCnossosParameters(vehicle, speed, 1, 0, 0);
        RailwayTrackCnossosParameters trackParameters = new RailwayTrackCnossosParameters(160, "NL_BB1", "NL",
                impact, "", 0, 160, false, 1);
        return railwayCnossos.evaluate(vehicleParameters, trackParameters).getRailwaySourceList().get("ROLLING").getlW();
    }

    @Test
    public void Test_Dutch_Categories_Are_Single_Vehicles() throws IOException {
        // CNOSSOS-NL (Omgevingsregeling, Bijlage XXXIII, Tabel 2.3.j) gives each Dutch category as one vehicle with its
        // own length and number of axles, and the traffic as numbers of those vehicles per hour.
        railwayCnossos.setVehicleDataFile("RailwayVehiclesCnossos.json");
        for (int category = 1; category <= 12; category++) {
            assertEquals(1, railwayCnossos.getNbCoach("NL_CAT" + category), "NL_CAT" + category);
        }
    }

    @Test
    public void Test_Vehicle_Vmax_Limit() throws IOException {
        railwayCnossos.setVehicleDataFile("RailwayVehiclesCnossos.json");
        double vMaxCat8 = railwayCnossos.getMaxSpeed("NL_CAT8");
        double vMaxExpected = 130.;
        assertEquals(vMaxExpected, vMaxCat8, 0.01);
        ObjectNode vNode = (ObjectNode) railwayCnossos.getVehicleNode("NL_CAT8");
        vNode.remove("Vmax");

        //testing fallback
        vMaxCat8 = railwayCnossos.getMaxSpeed("NL_CAT8");
        double vMaxExpectedFallback = 999.;
        assertEquals(vMaxExpectedFallback, vMaxCat8, 0.01);
    }

    @Test
    public void Test_Vmax() throws IOException {
        railwayCnossos.setVehicleDataFile("RailwayVehiclesCnossos.json");
        railwayCnossos.setTrainSetDataFile("RailwayTrainsets.json");
        railwayCnossos.setRailwayDataFile("RailwayEmissionCnossos.json");

        // Initiate Train
        String vehCat = "NL_CAT8";

        int rollingCondition = 0;
        double idlingTime = 0;
        double nBUnit = 1;

        // Initiate Section Train
        int nTracks = 1;
        String trackTransfer = "NL_BB1";
        String railRoughness = "NL";
        String impactNoise = "1";
        String bridgeTransfert = "0";
        int curvature = 0;
        boolean isTunnel = false;
        double vehiclePerHour = 1000;

        //limited by vehicleSpped
        double vehicleSpeed = 100;
        double vMaxInfra = 160;
        double vehicleCommercial = 140;

        double[] expectedValuesLWRolling = new double[]{85.0356275790203, 81.58351029336424, 81.85016281978399, 83.33976489966315, 82.28681880814882, 83.4686690054136, 85.93105562495579, 89.69743551503667, 89.08549350799547, 89.36103620382562, 89.1966481858318, 88.47702838866452, 89.69657732240154, 88.29720686001869, 87.88825879230899, 87.01392154824659, 85.87578766317526, 85.69547416608819, 82.98544960071986, 79.91544465256233, 77.67977119995606, 74.85492925014658, 72.54585957351998, 70.86333999093841};
        RailwayVehicleCnossosParameters vehicleParameters = new RailwayVehicleCnossosParameters(vehCat, vehicleSpeed, vehiclePerHour, rollingCondition, idlingTime);
        RailwayTrackCnossosParameters trackParameters = new RailwayTrackCnossosParameters(vMaxInfra, trackTransfer, railRoughness,
                impactNoise, bridgeTransfert, curvature, vehicleCommercial, isTunnel, nTracks);
        RailWayParameters lWRailWay = railwayCnossos.evaluate(vehicleParameters, trackParameters);

        double[] lWextract = lWRailWay.getRailwaySourceList().get("ROLLING").getlW();
        double[] lWCalculate = Utils.trainLWmperFreq(lWextract, nBUnit, 1);
        // Compare with expected Values
        for (int idFreq = 0; idFreq < 24; idFreq++) {
            assertEquals(expectedValuesLWRolling[idFreq], lWCalculate[idFreq], EPSILON_TEST1);
        }

        //limited by Vmax vehiclespeed (130)
         vehicleSpeed = 5000;
         vMaxInfra = 160;
         vehicleCommercial = 140;

        expectedValuesLWRolling = new double[]{87.54969983366365, 86.54603707311898, 84.8623902660814, 84.70523348185304, 82.7716998134384, 82.98776531870524, 84.25749976858529, 88.94899083419682, 89.39145390987349, 89.54697905503986, 89.52705236723705, 90.23754211877639, 91.5567850415151, 91.81504840958877, 89.77801296078712, 88.78474104561082, 89.5540219073869, 89.22164976179997, 85.00318090023626, 82.36670153730523, 79.62795077374773, 77.01031134267114, 74.50086268386653, 72.44098460810221};
        vehicleParameters = new RailwayVehicleCnossosParameters(vehCat, vehicleSpeed, vehiclePerHour, rollingCondition, idlingTime);
        trackParameters = new RailwayTrackCnossosParameters(vMaxInfra, trackTransfer, railRoughness,
                impactNoise, bridgeTransfert, curvature, vehicleCommercial, isTunnel, nTracks);
        lWRailWay = railwayCnossos.evaluate(vehicleParameters, trackParameters);

        lWextract = lWRailWay.getRailwaySourceList().get("ROLLING").getlW();
        lWCalculate = Utils.trainLWmperFreq(lWextract, nBUnit, 1);
        // Compare with expected Values
        for (int idFreq = 0; idFreq < 24; idFreq++) {
            assertEquals(expectedValuesLWRolling[idFreq], lWCalculate[idFreq], EPSILON_TEST1);
        }

        ObjectNode vNode = (ObjectNode) railwayCnossos.getVehicleNode("NL_CAT8");
        vNode.remove("Vmax");

        //limited by VmaxCommercial
        vehicleSpeed = 5000;
        vMaxInfra = 160;
        vehicleCommercial = 140;

        expectedValuesLWRolling = new double[]{87.80896700246346, 87.53132450555256, 85.54382120226565, 85.18802786978557, 82.75458619212245, 83.24188976467177, 83.58338471466573, 88.64608635718687, 89.27296353283892, 89.82168594671896, 89.20286476066923, 90.74351983643352, 91.71731844080462, 92.59192971940789, 90.30350564974347, 88.97930903479569, 90.23574133024991, 90.06410942764273, 85.35336956792109, 82.94691429305296, 80.02372786783368, 77.47634951462896, 74.9563116743604, 72.8052227002117};
        vehicleParameters = new RailwayVehicleCnossosParameters(vehCat, vehicleSpeed, vehiclePerHour, rollingCondition, idlingTime);
        trackParameters = new RailwayTrackCnossosParameters(vMaxInfra, trackTransfer, railRoughness,
                impactNoise, bridgeTransfert, curvature, vehicleCommercial, isTunnel, nTracks);
        lWRailWay = railwayCnossos.evaluate(vehicleParameters, trackParameters);

        lWextract = lWRailWay.getRailwaySourceList().get("ROLLING").getlW();
        lWCalculate = Utils.trainLWmperFreq(lWextract, nBUnit, 1);
        // Compare with expected Values
        for (int idFreq = 0; idFreq < 24; idFreq++) {
            assertEquals(expectedValuesLWRolling[idFreq], lWCalculate[idFreq], EPSILON_TEST1);
        }

        //limited by VmaxInfra
        vehicleSpeed = 5000;
        vMaxInfra = 160;
        vehicleCommercial = 5000;

        expectedValuesLWRolling = new double[]{87.85586849125458, 88.3869564887285, 89.05145286877881, 87.19529277739333, 83.95731367252331, 83.3374979072442, 83.96625385539393, 87.60693515263586, 88.78373342115019, 89.7403258771715, 89.75197682216076, 90.39208759803819, 93.04043862621191, 93.17583955398433, 92.7085837637564, 90.3724464460148, 90.87291043993733, 92.15769325425761, 88.01217176240718, 83.93676133374842, 81.64761386215261, 78.55983634643331, 76.2365296225307, 74.03119936245403};
        vehicleParameters = new RailwayVehicleCnossosParameters(vehCat, vehicleSpeed, vehiclePerHour, rollingCondition, idlingTime);
        trackParameters = new RailwayTrackCnossosParameters(vMaxInfra, trackTransfer, railRoughness,
                impactNoise, bridgeTransfert, curvature, vehicleCommercial, isTunnel, nTracks);
        lWRailWay = railwayCnossos.evaluate(vehicleParameters, trackParameters);

        lWextract = lWRailWay.getRailwaySourceList().get("ROLLING").getlW();
        lWCalculate = Utils.trainLWmperFreq(lWextract, nBUnit, 1);
        // Compare with expected Values
        for (int idFreq = 0; idFreq < 24; idFreq++) {
            assertEquals(expectedValuesLWRolling[idFreq], lWCalculate[idFreq], EPSILON_TEST1);
        }

        //limited by 999 km/h
        vehicleSpeed = 5000;
        vMaxInfra = 5000;
        vehicleCommercial = 5000;

        expectedValuesLWRolling = new double[]{83.24886480119524, 85.18194002216853, 89.08151676196012, 92.67509382376258, 93.1075012304155, 97.6376961109153, 96.74493387168253, 98.86145954177923, 98.24730900016604, 98.10859179624859, 96.02424729354304, 92.4122913387775, 92.77580082543642, 93.3599323823175, 94.06481890077399, 95.48655373413371, 99.03245435289699, 102.51154951460222, 101.27120220108063, 100.30440813817992, 99.31995947816299, 96.91915418746535, 94.53430189935037, 91.16090275052957};
        vehicleParameters = new RailwayVehicleCnossosParameters(vehCat, vehicleSpeed, vehiclePerHour, rollingCondition, idlingTime);
        trackParameters = new RailwayTrackCnossosParameters(vMaxInfra, trackTransfer, railRoughness,
                impactNoise, bridgeTransfert, curvature, vehicleCommercial, isTunnel, nTracks);
        lWRailWay = railwayCnossos.evaluate(vehicleParameters, trackParameters);

        lWextract = lWRailWay.getRailwaySourceList().get("ROLLING").getlW();
        lWCalculate = Utils.trainLWmperFreq(lWextract, nBUnit, 1);
        // Compare with expected Values
        for (int idFreq = 0; idFreq < 24; idFreq++) {
            assertEquals(expectedValuesLWRolling[idFreq], lWCalculate[idFreq], EPSILON_TEST1);
        }
    }

    @Test
    public void Test_Cnossos_Rail_Lightrail_Indication() throws IOException {
        loadCnossosData();

        assertTrue(railwayCnossos.isLightRail("SNCF67"));
        assertTrue(railwayCnossos.isLightRail("SNCF68"));
        assertTrue(railwayCnossos.isLightRail("NL_CAT7"));
        assertTrue(railwayCnossos.isLightRail("NL_CAT10"));
        assertTrue(railwayCnossos.isLightRail("NL_trams"));

        // Missing Lightrail field defaults to heavy rail
        assertFalse(railwayCnossos.isLightRail("NL_CAT8"));
    }

    @Test
    public void Test_Cnossos_Rail_Minimum_Speed() throws IOException {
        loadCnossosData();

        // Vehicle flow is proportional to speed here, so the flow correction cancels and
        // the emitted level only depends on the speed used for the total effective roughness.
        double[] heavy20 = evaluateSource("NL_CAT8", 20, 20_000, "0", "ROLLING");
        double[] heavy40 = evaluateSource("NL_CAT8", 40, 40_000, "0", "ROLLING");
        double[] heavy50 = evaluateSource("NL_CAT8", 50, 50_000, "0", "ROLLING");
        assertArrayEquals(heavy50, heavy20, EPSILON_TEST1);
        assertArrayEquals(heavy50, heavy40, EPSILON_TEST1);

        double[] light20 = evaluateSource("NL_CAT10", 20, 20_000, "0", "ROLLING");
        double[] light30 = evaluateSource("NL_CAT10", 30, 30_000, "0", "ROLLING");
        double[] light40 = evaluateSource("NL_CAT10", 40, 40_000, "0", "ROLLING");
        assertArrayEquals(light30, light20, EPSILON_TEST1);

        boolean differs = false;
        for (int idFreq = 0; idFreq < light30.length; idFreq++) {
            if (Math.abs(light30[idFreq] - light40[idFreq]) > EPSILON_TEST1) {
                differs = true;
                break;
            }
        }
        assertTrue(differs, "40 km/h is above the light-rail minimum and must not be clamped");
    }

    @Test
    public void Test_Cnossos_Rail_Minimum_Speed_Bridge() throws IOException {
        loadCnossosData();

        // CNOSSOS formula (2.3.18) also uses the total effective roughness, so the minimum
        // speed applies to the bridge source as well.
        double[] bridge20 = evaluateSource("NL_CAT8", 20, 20_000, "EU2", "BRIDGE");
        double[] bridge50 = evaluateSource("NL_CAT8", 50, 50_000, "EU2", "BRIDGE");
        assertArrayEquals(bridge50, bridge20, EPSILON_TEST1);
    }

    @Test
    public void Test_Cnossos_Rail_Minimum_Speed_Does_Not_Affect_Flow() throws IOException {
        loadCnossosData();

        // Same flow and same clamped roughness speed, but different actual speeds: the only
        // difference must be the flow correction, which uses the actual speed.
        double flow = 20_000;
        double[] at20 = evaluateSource("NL_CAT8", 20, flow, "0", "ROLLING");
        double[] at50 = evaluateSource("NL_CAT8", 50, flow, "0", "ROLLING");
        double expectedFlowDelta = 10 * Math.log10(50. / 20.);
        for (int idFreq = 0; idFreq < at20.length; idFreq++) {
            assertEquals(at50[idFreq] + expectedFlowDelta, at20[idFreq], EPSILON_TEST1);
        }
    }

    private void loadCnossosData() throws IOException {
        railwayCnossos.setVehicleDataFile("RailwayVehiclesCnossos.json");
        railwayCnossos.setTrainSetDataFile("RailwayTrainsets.json");
        railwayCnossos.setRailwayDataFile("RailwayEmissionCnossos.json");
    }

    private double[] evaluateSource(String vehCat, double vehicleSpeed, double vehiclePerHour,
                                    String bridgeTransfert, String source) throws IOException {
        int rollingCondition = 0;
        double idlingTime = 0;
        int nTracks = 1;
        String trackTransfer = "NL_BB1";
        String railRoughness = "NL";
        String impactNoise = "1";
        int curvature = 0;
        boolean isTunnel = false;
        double vMaxInfra = 160;
        double vehicleCommercial = 140;

        RailwayVehicleCnossosParameters vehicleParameters = new RailwayVehicleCnossosParameters(vehCat,
                vehicleSpeed, vehiclePerHour, rollingCondition, idlingTime);
        RailwayTrackCnossosParameters trackParameters = new RailwayTrackCnossosParameters(vMaxInfra,
                trackTransfer, railRoughness, impactNoise, bridgeTransfert, curvature,
                vehicleCommercial, isTunnel, nTracks);
        return railwayCnossos.evaluate(vehicleParameters, trackParameters)
                .getRailwaySourceList().get(source).getlW();
    }

    @Test
    public void testSumRailwaySourceWithEmptyFirstSource() {
        // A traffic row with no train in the period gives an empty source list, it must not drop the next rows
        RailWayCnossosParameters empty = new RailWayCnossosParameters();
        RailWayCnossosParameters night = new RailWayCnossosParameters();
        night.addRailwaySource("ROLLING", new LineSource(new double[]{80, 90}, 0.05, "ROLLING"));
        RailWayCnossosParameters sum = RailWayCnossosParameters.sumRailwaySource(empty, night);
        assertArrayEquals(new double[]{80, 90}, sum.getRailwaySourceList().get("ROLLING").getlW(), EPSILON_TEST1);
    }

    /**
     * Directive (EU) 2015/996, 2.3.2: the contact filter is a term of the total effective roughness (2.3.7), and the
     * impact roughness is energy-added to that total (2.3.11). The energy that a joint adds must therefore be the same
     * with any contact filter.
     */
    @Test
    public void testImpactNoiseIsNotContactFiltered() throws IOException {
        double[] unfiltered = impactEnergy(0);
        double[] filtered = impactEnergy(-20);
        for (int idFreq = 0; idFreq < 24; idFreq++) {
            assertEquals(1, filtered[idFreq] / unfiltered[idFreq], 1e-9, "frequency index " + idFreq);
        }
    }

    private static double[] impactEnergy(double contactFilter) throws IOException {
        RailwayCnossos railway = new RailwayCnossos() {
            @Override
            public Double getContactFilter(String typeVehicle, int lambdaId) {
                return contactFilter;
            }
        };
        railway.setVehicleDataFile("RailwayVehiclesCnossos.json");
        railway.setRailwayDataFile("RailwayEmissionCnossos.json");
        RailwayVehicleCnossosParameters vehicle = new RailwayVehicleCnossosParameters("NL_CAT1", 80, 1, 0, 0);
        double[][] energy = new double[2][24];
        String[] impacts = {"", "NL_BB3_M2"};
        for (int i = 0; i < impacts.length; i++) {
            RailwayTrackCnossosParameters track = new RailwayTrackCnossosParameters(160, "NL_BB1", "NL",
                    impacts[i], "", 0, 160, false, 1);
            double[] lW = railway.evaluate(vehicle, track).getRailwaySourceList().get("ROLLING").getlW();
            for (int idFreq = 0; idFreq < 24; idFreq++) {
                energy[i][idFreq] = Math.pow(10, lW[idFreq] / 10);
            }
        }
        for (int idFreq = 0; idFreq < 24; idFreq++) {
            energy[1][idFreq] -= energy[0][idFreq];
        }
        return energy[1];
    }
}
