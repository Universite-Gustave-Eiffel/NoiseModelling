/**
 * NoiseModelling is a library capable of producing noise maps. It can be freely used either for research and education, as well as by experts in a professional use.
 * <p>
 * NoiseModelling is distributed under GPL 3 license. You can read a copy of this License in the file LICENCE provided with this software.
 * <p>
 * Official webpage : http://noise-planet.org/noisemodelling.html
 * Contact: contact@noise-planet.org
 */

package org.noise_planet.noisemodelling.emission.utils;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class InterpLinearTest {

    @Test
    public void testInterpLinear() {
        double[] x = {0, 1, 2};
        double[] y = {0, 10, 20};
        assertArrayEquals(new double[] {0, 5, 10, 15, 20},
                interpLinear.interpLinear(x, y, new double[] {0, 0.5, 1, 1.5, 2}), 1e-12);
        double[] outside = interpLinear.interpLinear(x, y, new double[] {-1, 3});
        assertTrue(Double.isNaN(outside[0]) && Double.isNaN(outside[1]));
        assertThrows(IllegalArgumentException.class,
                () -> interpLinear.interpLinear(new double[] {0, 1, 1}, new double[] {0, 1, 2},
                        new double[] {0.5}));
    }
}
