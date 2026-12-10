/**
 * NoiseModelling is a library capable of producing noise maps. It can be freely used either for research and education, as well as by experts in a professional use.
 * <p>
 * NoiseModelling is distributed under GPL 3 license. You can read a copy of this License in the file LICENCE provided with this software.
 * <p>
 * Official webpage : http://noise-planet.org/noisemodelling.html
 * Contact: contact@noise-planet.org
 */
package org.noise_planet.noisemodelling.jdbc.utils;

import org.locationtech.jts.algorithm.ConvexHull;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Envelope;
import org.locationtech.jts.geom.GeometryFactory;


/**
 * This class collects coordinates and, for each corner of the final envelope, keeps the Z value of the
 * point that is nearest to that corner.
 *
 * <p>Only the convex hull vertices of the collected points are retained. Each corner of the (expanded)
 * envelope lies outside, or on, the point set, and the nearest point of a set to such an exterior query
 * point is always a vertex of the convex hull. Restricting the nearest-point search to hull vertices is
 * therefore exact. The hull is maintained incrementally: the convex hull of a set equals the convex hull
 * of its current hull vertices plus any new point, and a point that is interior to the current hull can
 * never become a hull vertex later (the hull only grows), so interior points can be safely dropped.
 * Memory is therefore proportional to the number of hull vertices rather than the total number of points
 */
public class CornerZCollector {

    private static final GeometryFactory GEOMETRY_FACTORY = new GeometryFactory();

    private final Envelope envelope = new Envelope();
    // Current convex hull vertices, null until at least one point is added
    private Coordinate[] hull;

    /**
     * Adds a coordinate to the collector.
     * @param c The coordinate to add.
     */
    public void addCoordinate(Coordinate c) {
        envelope.expandToInclude(c);
        if (hull == null) {
            hull = new Coordinate[] {c};
        } else {
            Coordinate[] combined = new Coordinate[hull.length + 1];
            System.arraycopy(hull, 0, combined, 0, hull.length);
            combined[hull.length] = c;
            hull = new ConvexHull(combined, GEOMETRY_FACTORY).getConvexHull().getCoordinates();
        }
    }

    public void expandEnvelope(double distance) {
        envelope.expandBy(distance);
    }

    /**
     * Returns the coordinates of the corners with the Z values of the nearest collected point.
     * @return An array of coordinates representing the corners with the best Z values or null if no points have been added.
     */
    public Coordinate[] getCorners() {
        if (hull == null) return null;

        Coordinate[] corners = new Coordinate[] {
                new Coordinate(envelope.getMinX(), envelope.getMinY()),
                new Coordinate(envelope.getMaxX(), envelope.getMinY()),
                new Coordinate(envelope.getMaxX(), envelope.getMaxY()),
                new Coordinate(envelope.getMinX(), envelope.getMaxY())
        };

        Coordinate[] result = new Coordinate[4];
        for (int i = 0; i < 4; i++) {
            Coordinate bestPoint = hull[0];
            double bestDist = corners[i].distance(bestPoint);
            for (int j = 1; j < hull.length; j++) {
                Coordinate c = hull[j];
                double dist = corners[i].distance(c);
                if (dist < bestDist) {
                    bestDist = dist;
                    bestPoint = c;
                }
            }
            result[i] = new Coordinate(corners[i].x, corners[i].y, bestPoint.getZ());
        }
        return result;
    }
}
