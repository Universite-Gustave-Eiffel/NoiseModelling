package org.noise_planet.noisemodelling.jdbc.utils;

import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;

import static org.junit.jupiter.api.Assertions.*;

public class DemBoundaryZCollectorTest {

    /**
     * When the envelope is expanded, a corner must take the Z of the point nearest to the expanded
     * corner, which can differ from the point nearest to the unexpanded corner.
     */
    @Test
    public void testExpandedCornersTakeNearestPointZ() {
        DemBoundaryZCollector collector = new DemBoundaryZCollector();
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
        DemBoundaryZCollector collector = new DemBoundaryZCollector();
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
        assertTrue(corners.length >= 4);
        for (int i = 0; i < 4; i++) {
            assertTrue(expected[i].equals3D(corners[i]), "Corner " + i + ": " + corners[i]);
        }
    }

    /**
     * Each hull vertex must be projected orthogonally onto the closest side of the expanded
     * envelope, keeping its own Z value.
     */
    @Test
    public void testHullVerticesProjectedToClosestSide() {
        DemBoundaryZCollector collector = new DemBoundaryZCollector();
        // 3x3 DEM grid, Z = 10 * x + y. Hull = the 4 outer corners.
        for (int x = 0; x < 3; x++) {
            for (int y = 0; y < 3; y++) {
                collector.addCoordinate(new Coordinate(x, y, 10 * x + y));
            }
        }
        collector.expandEnvelope(10);
        // Expanded envelope: minX=-10, minY=-10, maxX=12, maxY=12
        Coordinate[] expectedProjections = new Coordinate[] {
                new Coordinate(0, -10, 0), new Coordinate(2, -10, 20),
                new Coordinate(2, 12, 22), new Coordinate(0, 12, 2)};
        Coordinate[] corners = collector.getCorners();
        assertTrue(corners.length > 4);
        for (Coordinate expected : expectedProjections) {
            assertTrue(containsCoordinate(corners, expected),
                    "Missing projection: " + expected);
        }
        // no duplicate points should be returned
        for (int i = 0; i < corners.length; i++) {
            for (int j = i + 1; j < corners.length; j++) {
                assertFalse(corners[i].equals2D(corners[j]),
                        "Duplicate point: " + corners[i]);
            }
        }
    }

    private boolean containsCoordinate(Coordinate[] coords, Coordinate target) {
        for (Coordinate c : coords) {
            if (target.equals2D(c)) return true;
        }
        return false;
    }
}
