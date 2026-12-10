package org.noise_planet.noisemodelling.jdbc.utils;

import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;

import static org.junit.jupiter.api.Assertions.*;

public class CornerZCollectorTest {

    /**
     * When the envelope is expanded, a corner must take the Z of the point nearest to the expanded
     * corner, which can differ from the point nearest to the unexpanded corner.
     */
    @Test
    public void testExpandedCornersTakeNearestPointZ() {
        CornerZCollector collector = new CornerZCollector();
        // The point nearest to the unexpanded upper-right corner is (7,7,2), but after expansion the
        // nearest point to the upper-right corner is (10,5,1).
        collector.addCoordinate(new Coordinate(0, 10, 0));
        collector.addCoordinate(new Coordinate(10, 5, 1));
        collector.addCoordinate(new Coordinate(7, 7, 2));
        collector.expandEnvelope(20);
        Coordinate[] expected = new Coordinate[] {new Coordinate(-20, -15, 0), new Coordinate(30, -15, 1),
                new Coordinate(30, 30, 1), new Coordinate(-20, 30, 0)};
        Coordinate[] corners = collector.getCorners();
        for (int i = 0; i < 4; i++) {
            assertTrue(expected[i].equals3D(corners[i]), "Corner " + i + ": " + corners[i]);
        }
    }

    /**
     * Each corner of the expanded envelope must take the Z of its nearest DEM point
     */
    @Test
    public void testCornersTakeNearestPointZ() {
        CornerZCollector collector = new CornerZCollector();
        // 3x3 DEM grid, Z = 10 * x + y
        for (int x = 0; x < 3; x++) {
            for (int y = 0; y < 3; y++) {
                collector.addCoordinate(new Coordinate(x, y, 10 * x + y));
            }
        }
        collector.expandEnvelope(10);
        Coordinate[] expected = new Coordinate[] {new Coordinate(-10, -10, 0), new Coordinate(12, -10, 20),
                new Coordinate(12, 12, 22), new Coordinate(-10, 12, 2)};
        Coordinate[] corners = collector.getCorners();
        for (int i = 0; i < 4; i++) {
            assertTrue(expected[i].equals3D(corners[i]), "Corner " + i + ": " + corners[i]);
        }
    }
}
