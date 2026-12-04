/**
 * NoiseModelling is a library capable of producing noise maps. It can be freely used either for research and education, as well as by experts in a professional use.
 * <p>
 * NoiseModelling is distributed under GPL 3 license. You can read a copy of this License in the file LICENCE provided with this software.
 * <p>
 * Official webpage : http://noise-planet.org/noisemodelling.html
 * Contact: contact@noise-planet.org
 */

package org.noise_planet.noisemodelling.emission.railway;

import org.junit.jupiter.api.Test;
import org.noise_planet.noisemodelling.emission.railway.cnossos.RailwayTrackCnossosParameters;
import org.noise_planet.noisemodelling.emission.railway.cnossosvar.RailwayCnossosvar;
import org.noise_planet.noisemodelling.emission.railway.cnossosvar.RailwayVehicleCnossosParametersvar;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class RailwayCnossosvarTest {
    private static final double EPSILON_TEST1 = 0.0001;

    @Test
    public void testMinimumSpeedWarning() throws IOException {
        RailwayCnossosvar railway = new RailwayCnossosvar();
        railway.setVehicleDataFile("RailwayVehiclesCnossos.json");
        railway.setRailwayDataFile("RailwayEmissionCnossos.json");

        Logger logger = Logger.getLogger(RailwayCnossosvar.class.getName());
        List<LogRecord> records = new ArrayList<>();
        Handler handler = new Handler() {
            @Override
            public void publish(LogRecord record) {
                records.add(record);
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        };
        logger.addHandler(handler);
        try {
            RailwayVehicleCnossosParametersvar vehicleParameters =
                    new RailwayVehicleCnossosParametersvar("NL_CAT8", 20, 0, 0);
            RailwayTrackCnossosParameters trackParameters =
                    new RailwayTrackCnossosParameters(160, "NL_BB1", "NL", "1", "0", 0, 140, false, 1);
            railway.evaluate(vehicleParameters, trackParameters);
        } finally {
            logger.removeHandler(handler);
        }

        assertTrue(records.stream().anyMatch(record -> record.getLevel() == Level.WARNING
                        && record.getMessage().contains("below the CNOSSOS minimum")),
                "A warning must be logged when the speed is below the CNOSSOS minimum");
    }

    @Test
    public void testNoImpactNoiseBelowMinimumSpeed() throws IOException {
        // Directive 2002/49/EC, Annex II, section 2.3.2: impact noise is not modelled below
        // 50 km/h for heavy rail and 30 km/h for light rail.
        RailwayCnossosvar railway = new RailwayCnossosvar();
        railway.setVehicleDataFile("RailwayVehiclesCnossos.json");
        railway.setRailwayDataFile("RailwayEmissionCnossos.json");
        assertImpactNoise(railway, "NL_CAT1", 50, new double[] {40, 80});
        assertImpactNoise(railway, "NL_CAT10", 30, new double[] {20, 40});
    }

    private void assertImpactNoise(RailwayCnossosvar railway, String vehicle, double minimumSpeed,
                                   double[] speeds) throws IOException {
        for (double speed : speeds) {
            double[] plain = rolling(railway, vehicle, speed, "");
            double[] jointed = rolling(railway, vehicle, speed, "NL_BB3_M2");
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

    private double[] rolling(RailwayCnossosvar railway, String vehicle, double speed, String impact)
            throws IOException {
        RailwayVehicleCnossosParametersvar vehicleParameters =
                new RailwayVehicleCnossosParametersvar(vehicle, speed, 0, 0);
        RailwayTrackCnossosParameters trackParameters = new RailwayTrackCnossosParameters(160, "NL_BB1", "NL",
                impact, "", 0, 160, false, 1);
        return railway.evaluate(vehicleParameters, trackParameters)
                .getRailwaySourceList().get("ROLLING").getlW();
    }
}
