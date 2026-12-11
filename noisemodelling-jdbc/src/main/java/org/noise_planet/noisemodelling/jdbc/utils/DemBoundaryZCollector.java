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

import java.util.LinkedHashSet;
import java.util.Set;


/**
 * This class collects coordinates and produces the points to place on the expanded envelope that bound
 * the DEM data, so that the mesh built outside the DEM ("out of the dem" triangles) extends the terrain
 * towards the simulation envelope in a continuous way.
 *
 * <p>It returns two kinds of points:
 * <ul>
 *   <li>the four corners of the (expanded) envelope, each taking the Z value of the collected point that
 *       is nearest to that corner;</li>
 *   <li>for each convex hull vertex of the collected points, its orthogonal projection onto the closest
 *       side of the (expanded) envelope, keeping the Z value of that vertex.</li>
 * </ul>
 *
 * <p>Only the convex hull vertices of the collected points are retained. Each corner of the (expanded)
 * envelope lies outside, or on, the point set, and the nearest point of a set to such an exterior query
 * point is always a vertex of the convex hull. Restricting the nearest-point search to hull vertices is
 * therefore exact. The hull is maintained incrementally: the convex hull of a set equals the convex hull
 * of its current hull vertices plus any new point, and a point that is interior to the current hull can
 * never become a hull vertex later (the hull only grows), so interior points can be safely dropped.
 * Memory is therefore proportional to the number of hull vertices rather than the total number of points
 */
public class DemBoundaryZCollector {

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
     * Returns the coordinates of the envelope corners (with the Z values of the nearest collected point)
     * followed by the projections of each hull vertex onto the closest side of the envelope.
     * @return An array of coordinates representing the boundary points with their Z values or null if no points have been added.
     */
    public Coordinate[] getCorners() {
        if (hull == null) return null;

        Coordinate[] corners = new Coordinate[] {
                new Coordinate(envelope.getMinX(), envelope.getMinY()),
                new Coordinate(envelope.getMaxX(), envelope.getMinY()),
                new Coordinate(envelope.getMaxX(), envelope.getMaxY()),
                new Coordinate(envelope.getMinX(), envelope.getMaxY())
        };

        Set<Coordinate> result = new LinkedHashSet<>(4 + hull.length);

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
            result.add(new Coordinate(corners[i].x, corners[i].y, bestPoint.getZ()));
        }

        // Project each hull vertex onto the closest side of the expanded envelope,
        // keeping the Z value of that vertex.
        for (Coordinate c : hull) {
            result.add(projectToClosestSide(c));
        }

        return result.toArray(new Coordinate[0]);
    }

    /**
     * Projects a coordinate orthogonally onto the closest side of the expanded envelope,
     * preserving its Z value.
     * @param c The coordinate to project.
     * @return The projected coordinate lying on the envelope boundary.
     */
    private Coordinate projectToClosestSide(Coordinate c) {
        double dxLeft = c.x - envelope.getMinX();
        double dxRight = envelope.getMaxX() - c.x;
        double dyBottom = c.y - envelope.getMinY();
        double dyTop = envelope.getMaxY() - c.y;

        double minX = Math.min(dxLeft, dxRight);
        double minY = Math.min(dyBottom, dyTop);

        if (minX < minY) {
            if (dxLeft <= dxRight) {
                return new Coordinate(envelope.getMinX(), c.y, c.getZ());
            } else {
                return new Coordinate(envelope.getMaxX(), c.y, c.getZ());
            }
        } else {
            if (dyBottom <= dyTop) {
                return new Coordinate(c.x, envelope.getMinY(), c.getZ());
            } else {
                return new Coordinate(c.x, envelope.getMaxY(), c.getZ());
            }
        }
    }
}
