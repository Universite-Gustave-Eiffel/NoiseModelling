package org.noise_planet.noisemodelling.propagation.cnossos;

import org.locationtech.jts.algorithm.CGAlgorithms3D;
import org.locationtech.jts.geom.*;
import org.locationtech.jts.math.Vector2D;
import org.locationtech.jts.math.Vector3D;
import org.locationtech.jts.triangulate.quadedge.Vertex;
import org.noise_planet.noisemodelling.pathfinder.path.Scene;
import org.noise_planet.noisemodelling.pathfinder.profilebuilder.CutPoint;
import org.noise_planet.noisemodelling.pathfinder.profilebuilder.CutPointGroundEffect;
import org.noise_planet.noisemodelling.pathfinder.profilebuilder.CutPointReflection;
import org.noise_planet.noisemodelling.pathfinder.profilebuilder.CutPointVEdgeDiffraction;
import org.noise_planet.noisemodelling.pathfinder.profilebuilder.CutPointWall;
import org.noise_planet.noisemodelling.pathfinder.profilebuilder.CutProfile;
import org.noise_planet.noisemodelling.pathfinder.utils.geometry.JTSUtility;
import org.noise_planet.noisemodelling.pathfinder.utils.geometry.Orientation;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static java.lang.Math.*;
import static org.noise_planet.noisemodelling.pathfinder.utils.geometry.CurvedProfileGenerator.toCurve;
import static org.noise_planet.noisemodelling.propagation.cnossos.PointPath.POINT_TYPE.*;
import static org.noise_planet.noisemodelling.pathfinder.utils.geometry.GeometryUtils.projectPointOnLine;

/**
 * Generate a CnossosPath from a vertical cut plane data
 */
public class CnossosPathBuilder {
    public static final double ALPHA0 = 2e-4;
    private static final double EPSILON = 1e-7;

    /**
     * Look for a diffraction over an edge of the terrain or of an obstacle when the direct ray is not blocked.
     * Following Directive 2002/49/EC, Annex II, 2.5.6, the edge D with the largest path difference is selected
     * first, then the two conditions (path difference above -lambda/20 and Rayleigh criterion) are tested on this
     * edge only. If they are not met, no diffraction is computed and the path keeps a single mean ground plane.
     * @param srSeg direct source-receiver segment path
     * @param cutProfile cut profile with the terrain, walls and ground-effect cut points
     * @param pathParameters path parameters updated with the Rayleigh diffraction deltas
     * @param dSR direct line segment between the source and the receiver
     * @param segments segment paths of the propagation path
     * @param points point paths of the propagation path
     * @param pts2D 2D coordinates of the cut profile along the direct ray
     * @param pts2DGround 2D coordinates of the ground points along the direct ray
     * @param cut2DGroundIndex for each cut point, the index of its ground point in pts2DGround
     * @param exactFrequencyArray exact centre frequencies of the frequency bands
     */
    public static void computeRayleighDiff(SegmentPath srSeg, CutProfile cutProfile, CnossosPath pathParameters,
                                     LineSegment dSR, List<SegmentPath> segments, List<PointPath> points,
                                     List<Coordinate> pts2D, Coordinate[] pts2DGround, List<Integer> cut2DGroundIndex,
                                           List<Double> exactFrequencyArray) {
        final List<CutPoint> cuts = cutProfile.cutPoints;
        Coordinate src = pts2D.getFirst();
        Coordinate rcv = pts2D.getLast();

        int i0Cut = findLargestPathDifferenceEdge(cuts, cut2DGroundIndex, pts2DGround, src, rcv, dSR, srSeg.d);
        if (i0Cut < 0) {
            return;
        }
        int iO = cut2DGroundIndex.get(i0Cut);
        Coordinate o = pts2DGround[iO];
        double dSO = src.distance(o);
        double dOR = o.distance(rcv);
        double deltaH = dSR.orientationIndex(o) * (dSO + dOR - srSeg.d);
        if (!isAboveInAnyBand(deltaH, -1. / 20, exactFrequencyArray)) {
            return;
        }

        //Plane S->O
        Coordinate[] soCoords = Arrays.copyOfRange(pts2DGround, 0, iO + 1);
        SegmentPath seg1 = computeSegment(src, o, JTSUtility.getMeanPlaneCoefficients(soCoords));
        //Plane O->R
        Coordinate[] orCoords = Arrays.copyOfRange(pts2DGround, iO, pts2DGround.length);
        SegmentPath seg2 = computeSegment(o, rcv, JTSUtility.getMeanPlaneCoefficients(orCoords));

        // Rayleigh criterion, computed with the image source S* and the image receiver R* of the two mean planes
        Coordinate srcPrime = new Coordinate(src.x + (seg1.sMeanPlane.x - src.x) * 2, src.y + (seg1.sMeanPlane.y - src.y) * 2);
        Coordinate rcvPrime = new Coordinate(rcv.x + (seg2.rMeanPlane.x - rcv.x) * 2, rcv.y + (seg2.rMeanPlane.y - rcv.y) * 2);
        LineSegment dSPrimeRPrime = new LineSegment(srcPrime, rcvPrime);
        double dPrimeSR = srcPrime.distance(rcvPrime);
        double dPrimeSO = srcPrime.distance(o);
        double dPrimeOR = o.distance(rcvPrime);
        double deltaPrimeH = dSPrimeRPrime.orientationIndex(o) * (dPrimeSO + dPrimeOR - dPrimeSR);
        if (!isAboveInAnyBand(deltaH + deltaPrimeH, 1. / 4, exactFrequencyArray)) {
            return;
        }
        srSeg.dPrime = dPrimeSR;
        seg1.dPrime = dPrimeSO;
        seg2.dPrime = dPrimeOR;

        CutPoint srcCut = cutProfile.getSource();
        CutPoint rcvCut = cutProfile.getReceiver();
        seg1.setGpath(cutProfile.getGPath(srcCut, cuts.get(i0Cut), Scene.DEFAULT_G_BUILDING), srcCut.getGroundCoefficient());
        seg2.setGpath(cutProfile.getGPath(cuts.get(i0Cut), rcvCut, Scene.DEFAULT_G_BUILDING), rcvCut.getGroundCoefficient());
        double dSPrimeO = seg1.sPrime.distance(o);
        double dSPrimeR = seg1.sPrime.distance(rcv);
        double dORPrime = o.distance(seg2.rPrime);
        double dSRPrime = src.distance(seg2.rPrime);
        if(!pathParameters.isFavourable()) {
            pathParameters.delta = deltaH;
            pathParameters.deltaPrime = deltaPrimeH;
            LineSegment sPrimeR = new LineSegment(seg1.sPrime, rcv);
            pathParameters.deltaSPrimeR = sPrimeR.orientationIndex(o)*(dSPrimeO + dOR - dSPrimeR);
            LineSegment sRPrime = new LineSegment(src, seg2.rPrime);
            pathParameters.deltaSRPrime = sRPrime.orientationIndex(o)*(dSO + dORPrime - dSRPrime);
        } else {
            double dOnR = seg2.d;
            double dSO0 = seg1.d;
            pathParameters.deltaSPrimeR = toCurve(dSPrimeO, dSPrimeR) + toCurve(pathParameters.e, dSPrimeR) + toCurve(dOnR, dSPrimeR) - toCurve(dSPrimeR, dSPrimeR);
            pathParameters.deltaSRPrime = toCurve(dSO0, dSRPrime) + toCurve(pathParameters.e, dSRPrime) + toCurve(dORPrime, dSRPrime) - toCurve(dSRPrime, dSRPrime);
            if(dSR.orientationIndex(o) == 1) {
                pathParameters.delta = toCurve(dSO, srSeg.d) + toCurve(dOR, srSeg.d) - toCurve(srSeg.d, srSeg.d);
            } else {
                Coordinate pA = dSR.pointAlong((o.x-src.x)/(rcv.x-src.x));
                pathParameters.delta =2*toCurve(src.distance(pA), srSeg.d) + 2*toCurve(pA.distance(rcv), srSeg.d) - toCurve(dSO, srSeg.d) - toCurve(dOR, srSeg.d) - toCurve(srSeg.d, srSeg.d);
            }
            if(dSPrimeRPrime.orientationIndex(o) == 1) {
                pathParameters.deltaPrime = toCurve(seg1.dPrime, srSeg.dPrime) + toCurve(seg2.dPrime, srSeg.dPrime) - toCurve(srSeg.dPrime, srSeg.dPrime);
            } else {
                Coordinate pA = dSPrimeRPrime.pointAlong((o.x-srcPrime.x)/(rcvPrime.x-srcPrime.x));
                pathParameters.deltaPrime =2*toCurve(srcPrime.distance(pA), srSeg.dPrime) + 2*toCurve(pA.distance(rcvPrime), srSeg.dPrime) - toCurve(seg1.dPrime, srSeg.dPrime) - toCurve(seg2.dPrime, srSeg.dPrime) - toCurve(srSeg.dPrime, srSeg.dPrime);
            }
        }
        segments.add(seg1);
        segments.add(seg2);
        points.add(new PointPath(o, o.z, new ArrayList<>(), DIFH_RCRIT));
    }

    /**
     * Find the edge D with the largest path difference along the direct ray between the source and the receiver.
     * Reflection points and ground-material boundaries are not terrain obstacles and are skipped. Several cut
     * points can map to the same ground point (a wall top followed by a ground effect and by the topography points
     * hidden by the building): they describe the same obstacle, so only the first of them is considered.
     * @param cuts cut points of the profile
     * @param cut2DGroundIndex for each cut point, the index of its ground point in pts2DGround
     * @param pts2DGround 2D coordinates of the ground points
     * @param src source 2D coordinate
     * @param rcv receiver 2D coordinate
     * @param dSR direct line segment between the source and the receiver
     * @param dSRLength length of the direct source-receiver segment
     * @return the index of the cut point of the edge, or -1 if the profile has no candidate edge
     */
    private static int findLargestPathDifferenceEdge(List<CutPoint> cuts, List<Integer> cut2DGroundIndex,
                                                     Coordinate[] pts2DGround, Coordinate src, Coordinate rcv,
                                                     LineSegment dSR, double dSRLength) {
        int bestCut = -1;
        double bestDeltaH = Double.NEGATIVE_INFINITY;
        Set<Integer> visitedGroundPoints = new HashSet<>();
        for (int i0Cut = 1; i0Cut < cuts.size() - 1; i0Cut++) {
            if (cuts.get(i0Cut) instanceof CutPointReflection ||
                    cuts.get(i0Cut) instanceof CutPointGroundEffect) {
                continue;
            }
            int iO = cut2DGroundIndex.get(i0Cut);
            if (!visitedGroundPoints.add(iO)) {
                continue;
            }
            Coordinate o = pts2DGround[iO];
            double deltaH = dSR.orientationIndex(o) * (src.distance(o) + o.distance(rcv) - dSRLength);
            if (deltaH > bestDeltaH) {
                bestDeltaH = deltaH;
                bestCut = i0Cut;
            }
        }
        return bestCut;
    }

    /**
     * @param value path difference (in metres) compared with the wavelength criterion
     * @param wavelengthRatio ratio applied to the wavelength (e.g. -1/20 for the path difference criterion or 1/4
     *                        for the Rayleigh criterion)
     * @param exactFrequencyArray exact centre frequencies of the frequency bands
     * @return true if value is above wavelengthRatio * lambda for at least one frequency band, with lambda
     * computed from the band centre frequency and a sound speed of 340 m/s
     */
    private static boolean isAboveInAnyBand(double value, double wavelengthRatio,
                                            List<Double> exactFrequencyArray) {
        for (double f : exactFrequencyArray) {
            if (value > wavelengthRatio * (340. / f)) {
                return true;
            }
        }
        return false;
    }


    /**
     * Compute the segment path
     * @param src source coordinate
     * @param rcv receiver coordinate
     * @param meanPlane mean plane coefficients
     * @return the calculated segment
     */
    public static SegmentPath computeSegment(Coordinate src, Coordinate rcv, double[] meanPlane) {
        return computeSegment(src, rcv, meanPlane, 0, 0);
    }

    /**
     * Compute the segment path with more attribute
     * @param src source coordinate
     * @param rcv receiver coordinate
     * @param meanPlane mean plane coefficients
     * @param gPath ground factor of the path
     * @param gS ground factor of the source
     * @return the computed segment path
     */

    public static SegmentPath computeSegment(Coordinate src, Coordinate rcv, double[] meanPlane, double gPath, double gS) {
        SegmentPath seg = new SegmentPath();
        Coordinate sourcePointOnMeanPlane = projectPointOnLine(src, meanPlane[0], meanPlane[1]);
        Coordinate receiverPointOnMeanPlane = projectPointOnLine(rcv, meanPlane[0], meanPlane[1]);
        Vector2D sourceToProjectedPoint = Vector2D.create(src, sourcePointOnMeanPlane);
        Vector2D receiverToProjectedPoint = Vector2D.create(rcv, receiverPointOnMeanPlane);
        seg.s = src;
        seg.r = rcv;
        seg.sMeanPlane = sourcePointOnMeanPlane;
        seg.rMeanPlane = receiverPointOnMeanPlane;
        seg.sPrime = Vector2D.create(sourcePointOnMeanPlane).add(sourceToProjectedPoint).toCoordinate();
        seg.rPrime = Vector2D.create(receiverPointOnMeanPlane).add(receiverToProjectedPoint).toCoordinate();

        seg.d = src.distance(rcv);
        seg.dp =sourcePointOnMeanPlane.distance(receiverPointOnMeanPlane);
        seg.zsH = src.distance(sourcePointOnMeanPlane);
        seg.zrH = rcv.distance(receiverPointOnMeanPlane);
        seg.a = meanPlane[0];
        seg.b = meanPlane[1];
        seg.testFormH = seg.dp/(30*(seg.zsH +seg.zrH));
        seg.gPath = gPath;
        seg.gPathPrime = seg.testFormH <= 1 ? seg.gPath*(seg.testFormH) + gS*(1-seg.testFormH) : seg.gPath; // 2.5.14
        double deltaZT = 6e-3 * seg.dp / (seg.zsH + seg.zrH);
        double deltaZS = ALPHA0 * pow((seg.zsH / (seg.zsH + seg.zrH)), 2) * (seg.dp*seg.dp / 2); //2.5.19
        seg.zsF = seg.zsH + deltaZS + deltaZT;
        double deltaZR = ALPHA0 * pow((seg.zrH / (seg.zsH + seg.zrH)), 2) * (seg.dp*seg.dp / 2);
        seg.zrF = seg.zrH + deltaZR + deltaZT;
        seg.testFormF = seg.dp/(30*(seg.zsF +seg.zrF));
        return seg;
    }

    /**
     * Given the vertical cut profile (can be a single plane or multiple like a folding panel) return the multiple contribution ray paths
     * following Cnossos specification, or empty if there is no valid path.
     * @param cutProfile Vertical cut of a domain
     * @param exactFrequencyArray Expected frequencies
     * @param gS Ground factor of the source area
     * @return The cnossos path or null
     */
    public static List<CnossosPath> computeCnossosPathsFromCutProfile(CutProfile cutProfile , List<Double> exactFrequencyArray, double gS) {
        List<CnossosPath> cnossosPaths = new ArrayList<>();
        if(cutProfile.profileType == CutProfile.PROFILE_TYPE.DIRECT ||
                cutProfile.profileType == CutProfile.PROFILE_TYPE.REFLECTION) {
            CnossosPath cnossosPath = computeCnossosPathFromCutProfile(cutProfile, exactFrequencyArray, gS, false);
            if(cnossosPath != null) cnossosPaths.add(cnossosPath);
            cnossosPath = computeCnossosPathFromCutProfile(cutProfile, exactFrequencyArray, gS, true);
            if(cnossosPath != null) cnossosPaths.add(cnossosPath);
        } else if (cutProfile.profileType == CutProfile.PROFILE_TYPE.LEFT ||
                cutProfile.profileType == CutProfile.PROFILE_TYPE.RIGHT) {
            CnossosPath cnossosPath = computeCnossosPathFromCutProfile(cutProfile, exactFrequencyArray, gS, cutProfile.curvedPath);
            if(cnossosPath != null) cnossosPaths.add(cnossosPath);
        }
        return cnossosPaths;
    }

    /**
     * Find the cut points that bound the propagation path in the plane of the profile: the source, the
     * horizontal diffraction edges and the receiver.
     * A lateral profile has no horizontal diffraction edge: its path is diffracted by vertical edges only and the
     * terrain only enters the mean ground plane (Directive 2002/49/EC, Annex II §2.5.6, vertical edge scenarios,
     * Eq. 2.5.33: Adif = Δdif(S,R)).
     * @param cutProfile Vertical cut of a domain
     * @param pts2D Cut points in the plane of the profile (altered by the curvature for a favourable path)
     * @return Indices of the hull points in the cut profile, source and receiver included
     */
    private static List<Integer> computeDiffractionHullIndices(CutProfile cutProfile, List<Coordinate> pts2D) {
        boolean isLateralProfile = cutProfile.profileType == CutProfile.PROFILE_TYPE.LEFT ||
                cutProfile.profileType == CutProfile.PROFILE_TYPE.RIGHT;
        if (isLateralProfile) {
            return List.of(0, pts2D.size() - 1);
        }
        return cutProfile.getConvexHullIndices(pts2D);
    }

    /**
     * Given the vertical cut profile (can be a single plane or multiple like a folding panel) return the ray path
     * following Cnossos specification, or null if there is no valid path.
     * @param cutProfile Vertical cut of a domain
     * @param exactFrequencyArray Expected frequencies
     * @param gS Ground factor of the source area
     * @param favourable Compute the favourable contribution for the provided profile
     * @return The cnossos path or null
     */
    public static CnossosPath computeCnossosPathFromCutProfile(CutProfile cutProfile , List<Double> exactFrequencyArray, double gS, boolean favourable) {
        if(favourable &&
                (cutProfile.profileType == CutProfile.PROFILE_TYPE.LEFT ||
                        cutProfile.profileType == CutProfile.PROFILE_TYPE.RIGHT)
                && !cutProfile.isCurvedPath()) {
            throw new IllegalArgumentException("A favourable path cannot be computed using lateral non curved cut profile");
        }
        // Check if source or receiver are below the ground
        if(cutProfile.getReceiver().coordinate.z < cutProfile.getReceiver().getzGround()
          || cutProfile.getSource().coordinate.z < cutProfile.getSource().getzGround()) {
            return null;
        }
        List<SegmentPath> segments = new ArrayList<>();
        List<PointPath> points = new ArrayList<>();

        // Use original cutPoints for all calculations (no transformation)
        final List<CutPoint> cutProfilePoints = cutProfile.cutPoints;

        List<Coordinate> pts2D = cutProfile.computePts2D();
        if(pts2D.size() != cutProfilePoints.size()) {
            throw new IllegalArgumentException("The two arrays size should be the same");
        }

        List<Integer> cut2DGroundIndex = new ArrayList<>(cutProfilePoints.size());
        Coordinate[] pts2DGround = cutProfile.computePts2DGround(cut2DGroundIndex).toArray(new Coordinate[0]);
        double[] meanPlane = JTSUtility.getMeanPlaneCoefficients(pts2DGround);
        Coordinate firstPts2D = pts2D.getFirst();
        Coordinate lastPts2D = pts2D.getLast();
        SegmentPath srPath = computeSegment(firstPts2D, lastPts2D, meanPlane, cutProfile.getGPath(), cutProfile.getSource().groundCoefficient);
        // Directive 2002/49/EC, section 2.5.3 "Significant heights above the ground":
        // "If the equivalent height of a point becomes negative, i.e. if the point is located
        //  below the mean ground plane, a null height is retained, and the equivalent point is
        //  then identical with its possible image."
        // Applied here only to DIRECT/REFLECTION SR segments. Lateral (LEFT/RIGHT) paths are
        // excluded because their 2D cut plane geometry differs from the vertical plane and
        // applying this rule there causes regressions (e.g. TC14).
        if(cutProfile.profileType == CutProfile.PROFILE_TYPE.DIRECT ||
                cutProfile.profileType == CutProfile.PROFILE_TYPE.REFLECTION) {
            double slopeNorm = Math.sqrt(1 + meanPlane[0] * meanPlane[0]);
            double signedZsH = (firstPts2D.y - (meanPlane[0] * firstPts2D.x + meanPlane[1])) / slopeNorm;
            double signedZrH = (lastPts2D.y - (meanPlane[0] * lastPts2D.x + meanPlane[1])) / slopeNorm;
            boolean needsRecompute = false;
            if(signedZsH < 0) {
                srPath.zsH = 0.0;
                needsRecompute = true;
            }
            if(signedZrH < 0) {
                srPath.zrH = 0.0;
                needsRecompute = true;
            }
            if(needsRecompute && (srPath.zsH + srPath.zrH) > 0) {
                double gPath = cutProfile.getGPath();
                srPath.testFormH = srPath.dp / (30 * (srPath.zsH + srPath.zrH));
                srPath.gPathPrime = srPath.testFormH <= 1 ? gPath * srPath.testFormH + gS * (1 - srPath.testFormH) : gPath;
                double deltaZT = 6e-3 * srPath.dp / (srPath.zsH + srPath.zrH);
                double deltaZS = ALPHA0 * pow((srPath.zsH / (srPath.zsH + srPath.zrH)), 2) * (srPath.dp * srPath.dp / 2);
                srPath.zsF = srPath.zsH + deltaZS + deltaZT;
                double deltaZR = ALPHA0 * pow((srPath.zrH / (srPath.zsH + srPath.zrH)), 2) * (srPath.dp * srPath.dp / 2);
                srPath.zrF = srPath.zrH + deltaZR + deltaZT;
                srPath.testFormF = srPath.dp / (30 * (srPath.zsF + srPath.zrF));
            }
        }
        srPath.setPoints2DGround(pts2DGround);
        srPath.dc = CGAlgorithms3D.distance(cutProfile.getReceiver().getCoordinate(),
                cutProfile.getSource().getCoordinate());
        CnossosPath cnossosPath = new CnossosPath(cutProfile);
        cnossosPath.setFavourable(favourable);
        cnossosPath.setPointList(points);
        cnossosPath.setSegmentList(segments);
        cnossosPath.setSRSegment(srPath);
        List<Coordinate> hullPts2D = pts2D;
        List<CutPoint> transformedCutPoints = null;
        if(favourable) {
            // Compute the altered profile for favourable path, also capture transformed cut points
            // for wall altitude checks later
            transformedCutPoints = new ArrayList<>();
            hullPts2D = cutProfile.computePts2D(true, transformedCutPoints);
        }
        List<Integer> hullPointsIndices = computeDiffractionHullIndices(cutProfile, hullPts2D);

        // Src if perceived source position from the receiver point of view
        Coordinate src = cutProfile.getSource().getCoordinate();

        // Move then check reflection height if there is diffraction on the path
        if(hullPointsIndices.size() > 2) {
            for (int i = 1; i < hullPointsIndices.size(); i++) {
                int i0 = hullPointsIndices.get(i - 1);
                int i1 = hullPointsIndices.get(i);
                LineSegment segmentHull = new LineSegment(pts2D.get(hullPointsIndices.get(i - 1)), pts2D.get(hullPointsIndices.get(i)));
                for (int pointIndex = i0 + 1; pointIndex < i1; pointIndex++) {
                    // Always use ORIGINAL cutPoints for wall altitude checks, not transformed ones
                    final CutPoint originalPoint = cutProfile.cutPoints.get(pointIndex);
                    // If the current point is the reflection point (not on the ground level)
                    if (originalPoint instanceof CutPointReflection &&
                            Double.compare(originalPoint.getCoordinate().z, originalPoint.getzGround()) != 0) {
                        CutPointReflection cutPointReflection = (CutPointReflection) originalPoint;
                        Coordinate interpolatedReflectionPoint = segmentHull.closestPoint(pts2D.get(pointIndex));

                        // Get the actual wall altitude at the reflection point using ORIGINAL coordinates
                        double wallAltitudeAtReflexionPoint = Vertex.interpolateZ(originalPoint.coordinate,
                                cutPointReflection.wall.p0, cutPointReflection.wall.p1);

                        // Check if the new elevation of the reflection point is not higher than the wall
                        if(wallAltitudeAtReflexionPoint + EPSILON >= interpolatedReflectionPoint.y) {
                            // update the reflection position in BOTH original cutPoint AND pts2D
                            originalPoint.getCoordinate().setZ(interpolatedReflectionPoint.y);
                            pts2D.get(pointIndex).setY(interpolatedReflectionPoint.y);
                        } else {
                            // Reflection is not valid, so the whole path is not valid
                            return null;
                        }
                    }
                }
            }
        }

        // Create segments from each diffraction point to the receiver
        for (int i = 1; i < hullPointsIndices.size(); i++) {
            int i0 = hullPointsIndices.get(i - 1);
            int i1 = hullPointsIndices.get(i);
            int i0Ground = cut2DGroundIndex.get(i0);
            int i1Ground = cut2DGroundIndex.get(i1);
            // Always use ORIGINAL cutPoints for geometric calculations, not transformed ones
            final CutPoint cutPt0 = cutProfile.cutPoints.get(i0);
            final CutPoint cutPt1 = cutProfile.cutPoints.get(i1);
            // ground index may be near the diffraction point
            // Depending on the range, we have to pick the bottom of the wall or the top of the wall point
            if (i1Ground - 1 > i0Ground && cutPt1 instanceof CutPointWall) {
                final CutPointWall cutPt1Wall = (CutPointWall) cutPt1;
                if(cutPt1Wall.intersectionType.equals(CutPointWall.INTERSECTION_TYPE.BUILDING_ENTER)) {
                    i1Ground -= 1;
                } else if (cutPt1Wall.intersectionType.equals(CutPointWall.INTERSECTION_TYPE.THIN_WALL_ENTER_EXIT)) {
                    i1Ground -= 2;
                }
            }
            if (points.isEmpty()) {
                // First segment, add the source point in the array
                points.add(new PointPath(pts2D.get(i0), cutPt0.getzGround(), SRCE));
                // look for the first reflection before the first diffraction, the source orientation is to the first reflection point
                Coordinate targetPosition = cutProfile.cutPoints.get(i1).getCoordinate();
                for (int pointIndex = i0 + 1; pointIndex < i1; pointIndex++) {
                    final CutPoint currentPoint = cutProfile.cutPoints.get(pointIndex);
                    if ((currentPoint instanceof CutPointReflection ||
                            currentPoint instanceof CutPointVEdgeDiffraction) &&
                            Double.compare(currentPoint.getCoordinate().z, currentPoint.getzGround()) != 0) {
                        // The first reflection (the one not at ground level)
                        // from the source coordinate is the direction of the propagation
                        targetPosition = currentPoint.getCoordinate();
                        break;
                    }
                }
                Orientation emissionDirection = computeOrientation(cutProfile.getSource().orientation,
                        cutProfile.cutPoints.get(i0).getCoordinate(), targetPosition);
                points.getFirst().orientation = emissionDirection;
                cutProfile.setRaySourceReceiverDirectivity(emissionDirection);
                src = pts2D.get(i0);
            }
            // Add reflection/vertical edge diffraction points/segments between i0 i1
            int previousPivotPoint = i0;
            int previousPivotGround = i0Ground;
            for (int pointIndex = i0 + 1; pointIndex < i1; pointIndex++) {
                final CutPoint currentPoint = cutProfile.cutPoints.get(pointIndex);
                if (currentPoint instanceof CutPointReflection &&
                        Double.compare(currentPoint.getCoordinate().z, currentPoint.getzGround()) != 0) {
                    // If the current point is a reflection and not before/after the reflection
                    CutPointReflection cutPointReflection = (CutPointReflection) currentPoint;
                    double wallAltitudeAtReflexionPoint = Vertex.interpolateZ(cutPointReflection.coordinate,
                            cutPointReflection.wall.p0, cutPointReflection.wall.p1);
                    // Validate that the reflection point does not go above the building.
                    // For favourable conditions, use the transformed (curvature-lowered) wall altitude;
                    // for homogeneous conditions, use the real wall altitude.
                    double checkWallAltitude = wallAltitudeAtReflexionPoint;
                    if (favourable && transformedCutPoints != null) {
                        CutPointReflection transformedReflection = (CutPointReflection) transformedCutPoints.get(pointIndex);
                        checkWallAltitude = Vertex.interpolateZ(transformedReflection.coordinate,
                                transformedReflection.wall.p0, transformedReflection.wall.p1);
                    }
                    if (pts2D.get(pointIndex).y > checkWallAltitude + EPSILON) {
                        // Reflection point is above the building, path is not valid
                        return null;
                    }
                    PointPath reflectionPoint = new PointPath(pts2D.get(pointIndex),currentPoint.getzGround(),
                            cutPointReflection.wallAlpha, REFL);
                    reflectionPoint.obstacleZ = wallAltitudeAtReflexionPoint;
                    points.add(reflectionPoint);
                } else if (currentPoint instanceof CutPointVEdgeDiffraction) {
                    // current point is a vertical edge diffraction (there is no additional points unlike reflection)
                    PointPath diffractionPoint = new PointPath(pts2D.get(pointIndex),currentPoint.getzGround(), new ArrayList<>(), DIFV);
                    points.add(diffractionPoint);
                    // Compute additional segment
                    Coordinate[] segmentGroundPoints = Arrays.copyOfRange(pts2DGround, previousPivotGround, cut2DGroundIndex.get(pointIndex) + 1);
                    meanPlane = JTSUtility.getMeanPlaneCoefficients(segmentGroundPoints);
                    SegmentPath seg = computeSegment(pts2D.get(previousPivotPoint), pts2D.get(pointIndex),
                            meanPlane, cutProfile.getGPathByIndex(previousPivotPoint, pointIndex, Scene.DEFAULT_G_BUILDING), gS);
                    seg.setPoints2DGround(segmentGroundPoints);
                    previousPivotGround = cut2DGroundIndex.get(pointIndex);
                    previousPivotPoint = pointIndex;
                    segments.add(seg);
                }
            }
            points.add(new PointPath(pts2D.get(i1), cutPt1.getzGround(), RECV));
            if(previousPivotPoint != i0 && i == hullPointsIndices.size() - 1) {
                // we added segments before i1 vertical plane diffraction point, but it is the last vertical plane
                // diffraction point, and we must add the remaining segment between the last horizontal diffraction point
                // and the last point
                Coordinate[] segmentGroundPoints = Arrays.copyOfRange(pts2DGround, previousPivotGround, pts2DGround.length);
                meanPlane = JTSUtility.getMeanPlaneCoefficients(segmentGroundPoints);
                SegmentPath seg = computeSegment(pts2D.get(previousPivotPoint), pts2D.getLast(),
                        meanPlane, cutProfile.getGPathByIndex(previousPivotPoint, cutProfile.cutPoints.size() - 1, Scene.DEFAULT_G_BUILDING),
                        gS);
                seg.setPoints2DGround(segmentGroundPoints);
                segments.add(seg);
            }
            if(hullPointsIndices.size() == 2) {
                // no diffraction over buildings/dem, we already computed SR segment
                break;
            }
            Coordinate[] segmentGroundPoints = Arrays.copyOfRange(pts2DGround, i0Ground,i1Ground + 1);
            meanPlane = JTSUtility.getMeanPlaneCoefficients(segmentGroundPoints);
            SegmentPath path = computeSegment(pts2D.get(i0), pts2D.get(i1), meanPlane,
                    cutProfile.getGPathByIndex(i0, i1, Scene.DEFAULT_G_BUILDING),
                    cutProfile.cutPoints.get(i0).groundCoefficient);
            path.dc = cutPt0.getCoordinate().distance3D(cutPt1.getCoordinate());
            path.setPoints2DGround(segmentGroundPoints);
            segments.add(path);
            if (i != hullPointsIndices.size() - 1) {
                PointPath pt = points.getLast();
                pt.type = DIFH;
                if(cutPt1 instanceof CutPointWall) {
                    pt.alphaWall = ((CutPointWall) cutPt1).wallAlpha;
                }
            }
        }

        if(points.isEmpty()) {
            return null;
        }

        Coordinate rcv = points.getLast().coordinate;
        PointPath p0 = points.stream().filter(p -> p.type.equals(DIFH)).findFirst().orElse(null);
        if(p0==null){
            // Direct propagation (no diffraction over obstructing objects)
            boolean horizontalPlaneDiffraction = cutProfile.cutPoints.stream()
                    .anyMatch(
                            cutPoint -> cutPoint instanceof CutPointVEdgeDiffraction);
            List<SegmentPath> rayleighSegments = new ArrayList<>();
            List<PointPath> rayleighPoints = new ArrayList<>();
            // do not check for rayleigh if the path is not direct between R and S
            if(!horizontalPlaneDiffraction) {
                // Check for Rayleigh criterion for segments computation
                LineSegment dSR = new LineSegment(firstPts2D, lastPts2D);
                // Look for diffraction over edge on free field (frequency dependent)
                computeRayleighDiff(srPath, cutProfile, cnossosPath, dSR, rayleighSegments, rayleighPoints, pts2D,
                        pts2DGround, cut2DGroundIndex, exactFrequencyArray);
            }
            if(rayleighSegments.isEmpty()) {
                // We don't have a Rayleigh diffraction over DEM. Only direct SR path
                if(segments.isEmpty()) {
                    segments.add(cnossosPath.getSRSegment());
                }
                // Compute cumulated distance between the first diffraction and the last diffraction point
                cnossosPath.e = 0;
                List<PointPath> diffPoints = points.stream().filter(pointPath -> pointPath.type != REFL).collect(Collectors.toList());
                for(int idPoint = 1; idPoint < diffPoints.size() - 2; idPoint++) {
                    cnossosPath.e += diffPoints.get(idPoint).coordinate.distance(diffPoints.get(idPoint+1).coordinate);
                }
                long difVPointCount = cnossosPath.getPointList().stream().
                        filter(pointPath -> pointPath.type.equals(DIFV)).count();
                double distance = difVPointCount == 0 ? cnossosPath.getSRSegment().d : cnossosPath.getSRSegment().dc;
                cnossosPath.delta = segments.getFirst().d + cnossosPath.e + segments.getLast().d - distance;
            } else {
                segments.addAll(rayleighSegments);
                // Rayleigh points are produced from the cut points and are not ordered
                // with the reflection points already in the list. Sort once by profile
                // distance and remove adjacent duplicates instead of inserting each
                // point at a computed index.
                points.addAll(rayleighPoints);
                sortAndDedupePoints(points);
            }
            return cnossosPath;
        }
        Coordinate c0 = p0.coordinate;
        PointPath pn = points.stream().filter(p -> p.type.equals(DIFH)).reduce((first, second) -> second).orElse(null);
        if(pn==null){
            return null;
        }
        Coordinate cn = pn.coordinate;

        SegmentPath seg1 = segments.getFirst();
        SegmentPath seg2 = segments.getLast();

        double dSO0 = seg1.d;
        double dOnR = seg2.d;
        LineSegment sr = new LineSegment(src, rcv);

        LineSegment sPrimeR = new LineSegment(seg1.sPrime, rcv);
        double dSPrimeR = seg1.sPrime.distance(rcv);
        double dSPrimeO = seg1.sPrime.distance(c0);
        // Compute cumulated distance between the first diffraction and the last diffraction point
        cnossosPath.e = 0;
        List<PointPath> diffPoints = points.stream().filter(pointPath -> pointPath.type != REFL).collect(Collectors.toList());
        for(int idPoint = 1; idPoint < diffPoints.size() - 2; idPoint++) {
            cnossosPath.e += diffPoints.get(idPoint).coordinate.distance(diffPoints.get(idPoint+1).coordinate);
        }
        if(favourable) {
            cnossosPath.deltaSPrimeR = toCurve(dSPrimeO, dSPrimeR) + toCurve(cnossosPath.e, dSPrimeR) + toCurve(dOnR, dSPrimeR) - toCurve(dSPrimeR, dSPrimeR);
        } else {
            cnossosPath.deltaSPrimeR = sPrimeR.orientationIndex(c0)*(dSPrimeO + cnossosPath.e + dOnR - dSPrimeR);
        }

        LineSegment sRPrime = new LineSegment(src, seg2.rPrime);
        double dSRPrime = src.distance(seg2.rPrime);
        double dORPrime = cn.distance(seg2.rPrime);

        if(favourable) {
            cnossosPath.deltaSRPrime = toCurve(dSO0, dSRPrime) + toCurve(cnossosPath.e, dSRPrime) + toCurve(dORPrime, dSRPrime) - toCurve(dSRPrime, dSRPrime);
        } else {
            cnossosPath.deltaSRPrime = (src.x>seg2.rPrime.x?-1:1)*sRPrime.orientationIndex(cn)*(dSO0 + cnossosPath.e + dORPrime - dSRPrime);
        }

        Coordinate srcPrime = new Coordinate(src.x + (seg1.sMeanPlane.x - src.x) * 2, src.y + (seg1.sMeanPlane.y - src.y) * 2);
        Coordinate rcvPrime = new Coordinate(rcv.x + (seg2.rMeanPlane.x - rcv.x) * 2, rcv.y + (seg2.rMeanPlane.y - rcv.y) * 2);

        LineSegment dSPrimeRPrime = new LineSegment(srcPrime, rcvPrime);
        srPath.dPrime = srcPrime.distance(rcvPrime);
        seg1.dPrime = srcPrime.distance(c0);
        seg2.dPrime = cn.distance(rcvPrime);

        if(!favourable || !(cutProfile.profileType == CutProfile.PROFILE_TYPE.DIRECT || cutProfile.profileType == CutProfile.PROFILE_TYPE.REFLECTION)) {
            long difVPointCount = cnossosPath.getPointList().stream().
                    filter(pointPath -> pointPath.type.equals(DIFV)).count();
            double distance = difVPointCount == 0 ? cnossosPath.getSRSegment().d : cnossosPath.getSRSegment().dc;
            cnossosPath.delta = sr.orientationIndex(c0) * (dSO0 + cnossosPath.e + dOnR - distance);
        } else {
            if (sr.orientationIndex(c0) == 1) {
                cnossosPath.delta = toCurve(seg1.d, srPath.d) + toCurve(cnossosPath.e, srPath.d) + toCurve(seg2.d, srPath.d) - toCurve(srPath.d, srPath.d);
            } else {
                Coordinate pA = sr.pointAlong((c0.x - src.x) / (rcv.x - src.x));
                cnossosPath.delta =
                        2 * toCurve(src.distance(pA), srPath.d) +
                        2 * toCurve(pA.distance(rcv), srPath.d) -
                        toCurve(seg1.d, srPath.d) -
                        toCurve(cnossosPath.e, srPath.d) -
                        toCurve(seg2.d, srPath.d) -
                        toCurve(srPath.d, srPath.d);
            }
        }

        if(!favourable) {
            cnossosPath.deltaPrime = dSPrimeRPrime.orientationIndex(c0) * (seg1.dPrime + cnossosPath.e + seg2.dPrime - srPath.dPrime);
        } else {
            if(dSPrimeRPrime.orientationIndex(c0) == 1) {
                cnossosPath.deltaPrime = toCurve(seg1.dPrime, srPath.dPrime) + toCurve(cnossosPath.e, srPath.dPrime) + toCurve(seg2.dPrime, srPath.dPrime) - toCurve(srPath.dPrime, srPath.dPrime);
            } else {
                Coordinate pA = dSPrimeRPrime.pointAlong((c0.x-srcPrime.x)/(rcvPrime.x-srcPrime.x));
                cnossosPath.deltaPrime =2*toCurve(srcPrime.distance(pA), srPath.dPrime) + 2*toCurve(pA.distance(rcvPrime), srPath.dPrime) - toCurve(seg1.dPrime, srPath.dPrime) - toCurve(cnossosPath.e, srPath.dPrime) - toCurve(seg2.dPrime, srPath.dPrime) - toCurve(srPath.dPrime, srPath.dPrime);
            }
        }
        return cnossosPath;
    }


    /**
     * Sort a point list by distance along the profile and remove adjacent duplicates.
     * <p>
     * Two points are duplicates only when they have the same type and the same profile
     * position. Points of different types are kept even when they share a position.
     * </p>
     * @param points Point list to sort and deduplicate in place
     */
    static void sortAndDedupePoints(List<PointPath> points) {
        points.sort(Comparator.comparingDouble(point -> point.coordinate.x));
        int writeIndex = 0;
        for (PointPath point : points) {
            if (writeIndex == 0 || !isSamePoint(points.get(writeIndex - 1), point)) {
                points.set(writeIndex++, point);
            }
        }
        if (writeIndex < points.size()) {
            points.subList(writeIndex, points.size()).clear();
        }
    }

    private static boolean isSamePoint(PointPath first, PointPath second) {
        return first.type == second.type && first.coordinate.equals2D(second.coordinate);
    }

    /**
     * Compute the orientation from a source orientation and two coordinates
     * @param sourceOrientation Source orientation
     * @param src Source coordinate
     * @param next Next coordinate
     * @return The computed orientation or null if the source orientation is null
     */
    private static Orientation computeOrientation(Orientation sourceOrientation, Coordinate src, Coordinate next){
        if(sourceOrientation == null) {
            return null;
        }
        Vector3D outgoingRay = new Vector3D(new Coordinate(next.x - src.x,
                next.y - src.y,
                next.z - src.z)).normalize();
        return Orientation.fromVector(Orientation.rotate(sourceOrientation, outgoingRay, true), 0);
    }
}
