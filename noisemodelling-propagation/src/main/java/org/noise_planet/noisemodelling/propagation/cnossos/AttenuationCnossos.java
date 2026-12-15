/**
 * NoiseModelling is a library capable of producing noise maps. It can be freely used either for research and education, as well as by experts in a professional use.
 * <p>
 * NoiseModelling is distributed under GPL 3 license. You can read a copy of this License in the file LICENCE provided with this software.
 * <p>
 * Official webpage : http://noise-planet.org/noisemodelling.html
 * Contact: contact@noise-planet.org
 */

package org.noise_planet.noisemodelling.propagation.cnossos;

import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.math.Vector3D;
import org.noise_planet.noisemodelling.pathfinder.utils.geometry.Orientation;
import org.noise_planet.noisemodelling.propagation.AttenuationParameters;
import org.noise_planet.noisemodelling.propagation.MeteoType;
import org.noise_planet.noisemodelling.propagation.SceneWithAttenuation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import static java.lang.Math.*;
import static org.noise_planet.noisemodelling.pathfinder.utils.AcousticIndicatorsFunctions.*;
import static org.noise_planet.noisemodelling.pathfinder.utils.AcousticIndicatorsFunctions.dBToW;
import static org.noise_planet.noisemodelling.propagation.cnossos.PointPath.POINT_TYPE.*;


/**
 * Return the dB value corresponding to the parameters
 * Following Directive 2015/996/EN
 * https://circabc.europa.eu/sd/a/9566c5b9-8607-4118-8427-906dab7632e2/Directive_2015_996_EN.pdf
 * @author Pierre Aumond
 */

public class AttenuationCnossos {

    private static final Logger LOGGER = LoggerFactory.getLogger(AttenuationCnossos.class);
    /**
     * Default is 0.18m (rail above ballast; ballast is considered as ground reference)
     */
    public static final double DEFAULT_H_RAIL = 0.18;

    /**
     * Compute attenuation of sound energy by distance. Minimum distance is one
     * meter.
     * Eq. 2.5.12
     * @param distance Distance in meter
     * @return Attenuated sound level. Take only account of geometric dispersion
     * of sound wave.
     */
    public static double getADiv(double distance) {
        return 20*log10(distance)+11;
    }

    /**
     * Compute the attenuation of atmospheric absorption
     * @param dist       Propagation distance
     * @param alpha_atmo Atmospheric alpha (dB/km)
     * @return atmospheric absorption
     */
    private static double getAAtm(double dist, double alpha_atmo) {
        return alpha_atmo * dist / 1000.;
    }


    /**
     * Eq. 2.5.15:
     * Compute Aground
     * @param cnossosPath Cnossos propagation path
     * @param segmentPath Cnossos path segment
     * @param attenuationOutput Output of the attenuation computation
     * @param data Parameters of the attenuation computation
     * @return list double with the values of AGround
     */
    public static double[] getAGroundCore(CnossosPath cnossosPath, SegmentPath segmentPath,
                                          CnossosAttenuationOutput attenuationOutput, AttenuationParameters data) {

        double[] aGround = new double[data.getFrequencies().size()];
        double aGroundMin;
        double AGround;

        for(int idfreq = 0; idfreq < data.getFrequencies().size(); idfreq++) {
            int fm = data.getFrequencies().get(idfreq);
            double gw = segmentPath.gw;
            double dp = segmentPath.dp;

            //NF S 31-133 page 41 c
            double k = 2 * Math.PI * fm / data.getCelerity();
            //NF S 31-113 page 41 w
            //eq 2.5.17
            double w = 0.0185 * pow(fm, 2.5) * pow(gw, 2.6) /
                    (pow(fm, 1.5) * pow(gw, 2.6) + 1.3e3 * pow(fm, 0.75) * pow(gw, 1.3) + 1.16e6);
            //NF S 31-113 page 41 Cf
            //eq 2.5.16
            double cf = dp * (1 + 3 * w * dp * pow(Math.E, -sqrt(w * dp))) / (1 + w * dp);
            //NF S 31-113 page 41 A sol

            if (cnossosPath.isFavourable()) {
                if (data.isPrime2520()) {
                    if (segmentPath.testFormF <= 1) {
                        aGroundMin = -3 * (1 - segmentPath.gm);
                    } else {
                        aGroundMin = -3 * (1 - segmentPath.gm) * (1 + 2 * (1 - (1 / segmentPath.testFormF)));
                    }
                } else {
                    if (segmentPath.testFormH <= 1) {
                        aGroundMin = -3 * (1 - segmentPath.gm);
                    } else {
                        aGroundMin = -3 * (1 - segmentPath.gm) * (1 + 2 * (1 - (1 / segmentPath.testFormH)));
                    }
                }
                /* eq. 2.5.20 */
                AGround = -10 * log10(4 * pow(k, 2) / pow(segmentPath.dp, 2) *
                        (pow(segmentPath.zsF, 2) - sqrt(2 * cf / k) * segmentPath.zsF + cf / k) *
                        (pow(segmentPath.zrF, 2) - sqrt(2 * cf / k) * segmentPath.zrF + cf / k));
            } else {
                /* eq. 2.5.15 */
                AGround = -10 * log10(4 * pow(k, 2)/ pow(segmentPath.dp, 2) *
                        (pow(segmentPath.zsH, 2) - sqrt(2 * cf / k) * segmentPath.zsH + cf / k) *
                        (pow(segmentPath.zrH, 2) - sqrt(2 * cf / k) * segmentPath.zrH + cf / k));
                /* eq. 2.5.18 */
                aGroundMin = -3 * (1 - segmentPath.gm);
            }
            aGround[idfreq] = Math.max(AGround, aGroundMin);

            //For testing purpose
            if(attenuationOutput.keepAbsorption) {
                attenuationOutput.groundAttenuation.w[idfreq] += w;
                attenuationOutput.groundAttenuation.cf[idfreq] = cf;
                attenuationOutput.groundAttenuation.aGround[idfreq] = aGround[idfreq];
            }
        }
        return aGround;
    }

    /**
     * Compute ARef
     * @param cnossosPath Cnossos propagation path
     * @param data Parameters of the attenuation computation
     * @return list double with the values of ARef
     */
    private static double[] getARef(CnossosPath cnossosPath, AttenuationParameters data) {
        double[] aRef = new double[data.getFrequencies().size()];
        Arrays.fill(aRef, 0.0);
        for (PointPath pointPath : cnossosPath.getPointList()) {
            if(pointPath.type.equals(REFL)) {
                for (int idf = 0; idf < data.getFrequencies().size(); idf++) {
                    List<Double> alpha = pointPath.alphaWall;
                    if (alpha != null && !alpha.isEmpty()) {
                        aRef[idf] += 10 * log10(1 - alpha.get(idf));
                    }
                }
            }
        }
        return aRef;
    }

    /**
     * Compute AGround
     * @param segmentPath Cnossos path segment
     * @param cnossosPath Cnossos propagation path
     * @param attenuationOutput Output of the attenuation computation
     * @param data Parameters of the attenuation computation
     * @return list double with the values of AGround
     */
    private static double[] aGround(SegmentPath segmentPath, CnossosPath cnossosPath,
                                    CnossosAttenuationOutput attenuationOutput, AttenuationParameters data) {
        // Here there is a debate if use the condition isgDisc or not
        // In Directive 2015-2019, isgDisc == true because the term – 3(1 – Gm) takes into account the fact that when the source and the receiver are far apart, the first reflection source side is no longer on the platform but on natural land.
        if (!(segmentPath.gPath == 0 && data.isgDisc())) {
            return getAGroundCore(cnossosPath, segmentPath, attenuationOutput, data);
        } else {
            double aGroundMin = getAGroundMin(segmentPath, cnossosPath);

            double[] aGround = new double[data.getFrequencies().size()];
            Arrays.fill(aGround, aGroundMin);

            //For testing purpose
            if(attenuationOutput.keepAbsorption) {
                attenuationOutput.groundAttenuation.aGround = aGround;
            }
            return aGround;
        }
    }

    /**
     * Return the minimum value of AGround
     * @param segmentPath Cnossos path segment
     * @param cnossosPath Cnossos propagation path
     * @return Minimum value of AGround
     */
    private static double getAGroundMin(SegmentPath segmentPath, CnossosPath cnossosPath) {
        double aGroundMin;

        if (cnossosPath.isFavourable()) {
            // The lower bound of Aground,F (calculated with unmodified heights) depends on the geometry of the path
            if (segmentPath.testFormH <= 1) {
                aGroundMin = -3 * (1 - segmentPath.gm);
            } else {
                aGroundMin = -3 * (1 - segmentPath.gm) * (1 + 2 * (1 - (1 / segmentPath.testFormH)));
            }
        } else {
            aGroundMin = -3;
        }
        return aGroundMin;
    }

    /**
     * Compute ADiv the attenuation
     * @param cnossosPath Cnossos propagation path
     * @param data Parameters of the attenuation computation
     * @return list double with the values of ADiv
     */
    public static double[] aDiv(CnossosPath cnossosPath, AttenuationParameters data) {
        double[] aDiv = new double[data.getFrequencies().size()];
        boolean hasDifVPoint = false;
        for (PointPath pointPath : cnossosPath.getPointList()) {
            if (pointPath.type.equals(DIFV)) {
                hasDifVPoint = true;
                break;
            }
        }
        Arrays.fill(aDiv, getADiv(!hasDifVPoint ? cnossosPath.getSRSegment().d : cnossosPath.getSRSegment().dc));
        return aDiv;
    }

    /**
     * Compute AAtm
     * @param alphaAtmosphericKm Absorption per km
     * @param distance Distance (m)
     * @return list double with the values of AAtm
     */
    public static double[] aAtm(double[] alphaAtmosphericKm, double distance) {
        // init
        double[] aAtm = new double[alphaAtmosphericKm.length];
        // init atmosphere
        for (int idfreq = 0; idfreq < aAtm.length; idfreq++) {
            aAtm[idfreq] = getAAtm(distance, alphaAtmosphericKm[idfreq]);
        }
        return aAtm;
    }

    /**
     *
     * @param pp Cnossos path
     * @param freq Frequency
     * @return true if the r-criterion is valid
     */
    private static boolean isValidRcrit(CnossosPath pp, int freq) {
        double lambda = 340.0/freq;
        // Eq 2.5.21: if delta >= 0, diffraction always applies; Rayleigh criterion only for delta < 0
        return pp.delta >= 0 || (pp.delta > -lambda / 20 && pp.delta > lambda / 4 - pp.deltaPrime);
    }

    /**
     * Compute ABoundary
     * @param path Cnossos propagation path
     * @param attenuationOutput Output of the attenuation computation
     * @param data Parameters of the attenuation computation
     * @return array of double with the values of ABoundary
     */
    public static double[] aBoundary(CnossosPath path, CnossosAttenuationOutput attenuationOutput,
                                     AttenuationParameters data) {
        double[] aGround = new double[data.getFrequencies().size()];
        double[] aDif = new double[data.getFrequencies().size()];
        // Count the diffraction points and find the first one once, before the frequency
        // loop, as they do not depend on the frequency. Only the presence of the DIFH_RCRIT
        // point depends on the Rayleigh criterion, so keep the first point with and without it.
        long difHCount = 0;
        long difVCount = 0;
        PointPath firstDif = null;
        PointPath firstDifWithRcrit = null;
        for (PointPath pointPath : path.getPointList()) {
            boolean difH = pointPath.type.equals(DIFH);
            boolean difV = pointPath.type.equals(DIFV);
            if (difH) {
                difHCount++;
            }
            if (difV) {
                difVCount++;
            }
            if ((difH || difV) && firstDif == null) {
                firstDif = pointPath;
            }
            if ((difH || difV || pointPath.type.equals(DIFH_RCRIT)) && firstDifWithRcrit == null) {
                firstDifWithRcrit = pointPath;
            }
        }
        boolean recordGround = attenuationOutput.groundAttenuation != null && attenuationOutput.groundAttenuation.aGround != null;
        attenuationOutput.aBoundary.init(data.getFrequencies().size());
        // Without diff
        for(int i=0; i<data.getFrequencies().size(); i++) {
            boolean isValidRCriterion = isValidRcrit(path, data.getFrequencies().get(i));
            PointPath first = isValidRCriterion ? firstDifWithRcrit : firstDif;
            // When the first diffraction is horizontal and the Rayleigh criterion is valid,
            // the ground attenuation is replaced by zero below, so do not compute it for
            // nothing (unless it is kept for the attenuation matrix export)
            boolean groundReplacedByDif = first != null && !first.type.equals(DIFV) && isValidRCriterion;
            if (!groundReplacedByDif || recordGround || attenuationOutput.keepAbsorption) {
                aGround[i] = path.isFavourable() ?
                        aGroundF(path, path.getSRSegment(), attenuationOutput, data, i) :
                        aGroundH(path, path.getSRSegment(), attenuationOutput, data, i);
                if (recordGround) {
                    attenuationOutput.groundAttenuation.aGround[i] = aGround[i];
                }
            }
            if (first != null) {
                aDif[i] = aDif(path, attenuationOutput, data, i, first.type, difHCount, difVCount);
                if (groundReplacedByDif) {
                    aGround[i] = 0.;
                }
            } else {
                aDif[i] = 0.;
            }

        }
        if(attenuationOutput.keepAbsorption) {
            attenuationOutput.aDif = aDif;
        }
        double[] aBoundary = new double[data.getFrequencies().size()];
        for(int i=0; i<data.getFrequencies().size(); i++) {
            aBoundary[i] = aGround[i] + aDif[i];
        }
        return aBoundary;
    }


    /**
     * Compute deltaRetrodif
     * Figure 2.5.36
     * @param reflect Cnossos propagation path
     * @param data Parameters of the attenuation computation
     * @return list double with the values of deltaRetrodif
     */
    public static double[] deltaRetrodif(CnossosPath reflect, AttenuationParameters data) {
        double[] retroDiff = new double[data.getFrequencies().size()];
        Arrays.fill(retroDiff, 0.);
        final Coordinate originalS = reflect.getSRSegment().s;
        final Coordinate originalR = reflect.getSRSegment().r;
        final double SR = originalS.distance(originalR);
        Coordinate s = originalS;
        Coordinate r = originalR;
        List<PointPath> pointList = reflect.getPointList();
        for (int idPoint = 0; idPoint < pointList.size(); idPoint++) {
            PointPath pointPath = pointList.get(idPoint);
            if (pointPath.type.equals(DIFH)) {
                // update the diffraction edge on the source side
                s = pointPath.coordinate;
            } else if (pointPath.type.equals(REFL)) {
                // Look for the next DIFH of the receiver
                for(int idPointNext=idPoint+1; idPointNext<pointList.size(); idPointNext++) {
                    PointPath pointPathNext = pointList.get(idPointNext);
                    if (pointPathNext.type.equals(DIFH)) {
                        r = pointPathNext.coordinate;
                        break;
                    }
                }
                //Get the point on the top of the obstacle
                Coordinate p = new Coordinate(pointPath.coordinate.x, pointPath.obstacleZ);
                double ch = 1.;
                if (reflect.isFavourable()) {
                    double SP = s.distance(p);
                    double PR = p.distance(r);
                    double gamma = 2 * max(1000, 8 * SR);
                    double e = reflect.e;
                    double SpO = gamma * asin(SP / gamma);
                    double OpR = gamma * asin(PR / gamma);
                    double SpR = gamma * asin(s.distance(r) / gamma);
                    double deltaPrime = -(SpO + OpR - SpR);
                    if (e < 0.3) {
                        for (int i = 0; i < data.getFrequencies().size(); i++) {
                            double lambda = 340.0 / data.getFrequencies().get(i);
                            double testForm = 40.0 / lambda * deltaPrime;
                            double dLRetro = testForm >= -2 ? 10 * ch * log10(3 + testForm) : 0; // 2.5.37
                            retroDiff[i] = dLRetro;
                        }
                    } else {
                        for (int i = 0; i < data.getFrequencies().size(); i++) {
                            double lambda = 340.0 / data.getFrequencies().get(i);
                            double x = 5.0 * lambda / e;
                            double Csecond = (1.0 + x * x) / (1.0/3.0 + x * x);
                            double testForm = 40.0 / lambda * Csecond * deltaPrime;
                            double dLRetro = testForm >= -2 ? 10 * ch * log10(3 + testForm) : 0; // 2.5.37
                            retroDiff[i] = dLRetro;
                        }

                    }
                } else {
                    //2.5.36 altered with ISO/TR 17534-4:2020-11 Chapter  5.15
                    double deltaPrime = s.distance(r) - s.distance(p) - p.distance(r);
                    for (int i = 0; i < data.getFrequencies().size(); i++) {
                        double lambda = 340.0 / data.getFrequencies().get(i);
                        double testForm = 40.0 / lambda * deltaPrime;
                        double dLRetro = testForm >= -2 ? 10 * ch * log10(3 + testForm) : 0; // 2.5.37
                        retroDiff[i] = dLRetro;
                    }
                }
            }
        }
        return retroDiff;
    }

    /**
     * Compute ADif
     * @param cnossosPath Cnossos path
     * @param attenuationOutput Output of the attenuation computation
     * @param data Attenuation parameters
     * @param frequencyIndex Index of frequency
     * @param type Type of diffraction
     * @return the value of ADiv
     */
    private static double aDif(CnossosPath cnossosPath, CnossosAttenuationOutput attenuationOutput,
                               AttenuationParameters data, int frequencyIndex, PointPath.POINT_TYPE type,
                               long difHCount, long difVCount) {
        SegmentPath first = cnossosPath.getSegmentList().getFirst();
        SegmentPath last = cnossosPath.getSegmentList().getLast();

        double ch = 1.;
        double lambda = 340.0 / data.getFrequencies().get(frequencyIndex);
        double cSecond = (type.equals(PointPath.POINT_TYPE.DIFH) && difHCount <= 1) || (type.equals(DIFV) && difVCount <= 1) || cnossosPath.e <= 0.3 ? 1. :
                (1+pow(5*lambda/ cnossosPath.e, 2))/(1./3+pow(5*lambda/ cnossosPath.e, 2));

        double _delta = cnossosPath.delta;

        double deltaDiffSR = 0;
        double testForm = 40 / lambda * cSecond * _delta;

        if(_delta >= 0 || (_delta > -lambda/20 && _delta > lambda/4 - cnossosPath.deltaPrime)) {
            deltaDiffSR = testForm>=-2 ? 10*ch*log10(3+testForm) : 0;
        } else if(type.equals(DIFH)) {
            return 0;
        }

        if(type.equals(DIFV)) {
            if(attenuationOutput.keepAbsorption) {
                attenuationOutput.aBoundary.deltaDiffSR[frequencyIndex] = deltaDiffSR;
            }
            return deltaDiffSR;
        }

        _delta = cnossosPath.deltaSPrimeR;
        testForm = 40/lambda*cSecond*_delta;
        double deltaDiffSPrimeR = testForm>=-2 ? 10*ch*log10(3+testForm) : 0;

        _delta = cnossosPath.deltaSRPrime;
        testForm = 40/lambda*cSecond*_delta;
        double deltaDiffSRPrime = testForm>=-2 ? 10*ch*log10(3+testForm) : 0;

        double aGroundSO = cnossosPath.isFavourable() ? aGroundF(cnossosPath, first, attenuationOutput, data, frequencyIndex) : aGroundH(cnossosPath, first, attenuationOutput, data, frequencyIndex);
        double aGroundOR = cnossosPath.isFavourable() ? aGroundF(cnossosPath, last, attenuationOutput, data, frequencyIndex, true) : aGroundH(cnossosPath, last, attenuationOutput, data, frequencyIndex, true);

        //If the source or the receiver are under the mean plane, change the computation of deltaDffSR and deltaGround
        //
        double deltaGroundSO;
        double deltaGroundOR;
        if(first.s.y >= first.sMeanPlane.y) {
            // If the source is above the mean plane
            deltaGroundSO = -20 * log10(1 + (pow(10, -aGroundSO / 20) - 1) * pow(10,
                    -(deltaDiffSPrimeR - deltaDiffSR) / 20));
        } else {
            // Source is below the mean plane
            //equation 2.5.31 et 2.5.33
            //https://eur-lex.europa.eu/legal-content/EN/TXT/PDF/?uri=CELEX:02002L0049-20210729
            deltaGroundSO = aGroundSO;
            deltaDiffSR = deltaDiffSPrimeR;
        }
        if(last.r.y >= last.rMeanPlane.y) {
            // If the receiver is above the mean plane
            deltaGroundOR = -20 * log10(1 + (pow(10, -aGroundOR / 20) - 1) * pow(10,
                    -(deltaDiffSRPrime - deltaDiffSR) / 20));
        } else {
            // Receiver is below the mean plane
            // equation 2.5.31 et 2.5.33
            // https://eur-lex.europa.eu/legal-content/EN/TXT/PDF/?uri=CELEX:02002L0049-20210729
            deltaGroundOR = aGroundOR;
            deltaDiffSR = deltaDiffSRPrime;
        }

        //Double check NaN values
        if(Double.isNaN(deltaGroundSO)){
            deltaGroundSO = aGroundSO;
            deltaDiffSR = deltaDiffSPrimeR;
        }
        if(Double.isNaN(deltaGroundOR)){
            deltaGroundOR = aGroundOR;
            deltaDiffSR = deltaDiffSRPrime;
        }

        double aDiff = min(25, max(0, deltaDiffSR)) + deltaGroundSO + deltaGroundOR;
        if(attenuationOutput.keepAbsorption) {
            attenuationOutput.aBoundary.deltaDiffSR[frequencyIndex] = deltaDiffSR;
            attenuationOutput.aBoundary.aGroundSO[frequencyIndex] = aGroundSO;
            attenuationOutput.aBoundary.aGroundOR[frequencyIndex] = aGroundOR;
            attenuationOutput.aBoundary.deltaDiffSPrimeR[frequencyIndex] = deltaDiffSPrimeR;
            attenuationOutput.aBoundary.deltaDiffSRPrime[frequencyIndex] = deltaDiffSRPrime;
            attenuationOutput.aBoundary.deltaGroundSO[frequencyIndex] = deltaGroundSO;
            attenuationOutput.aBoundary.deltaGroundOR[frequencyIndex] = deltaGroundOR;
            attenuationOutput.aBoundary.aDiff[frequencyIndex] = aDiff;
        }

        return aDiff;
    }

    /**
     * Calculate the value of CfK
     * @param cnossosPath Cnossos propagation path
     * @param path Cnossos path segment
     * @param data Parameters of the attenuation computation
     * @param idFreq Frequency index
     * @return a double list of the value of CfK
     */
    private static double[] computeCfKValues(CnossosPath cnossosPath, SegmentPath path, AttenuationParameters data, int idFreq) {
        return computeCfKValues(cnossosPath, path, data, idFreq, false);
    }

    /**
     * Calculate the value of Cfk with checking if the absorption coefficient is
     * @param cnossosPath Cnossos propagation path
     * @param path Cnossos path segment
     * @param data Parameters of the attenuation computation
     * @param idFreq Frequency index
     * @param forceGPath
     * @return
     */
    private static double[] computeCfKValues(CnossosPath cnossosPath, SegmentPath path,
                                             AttenuationParameters data, int idFreq, boolean forceGPath) {
        int fm = data.getFrequencies().get(idFreq);
        double c = data.getCelerity();
        double dp = path.dp;
        double k = 2*PI*fm/c;
        double gw = forceGPath ? path.gPath : cnossosPath.isFavourable() ? path.gPath : path.gPathPrime;
        double gw26 = pow(gw, 2.6);
        double w = 0.0185 * data.groundFm25[idFreq] * gw26 /
                (data.groundFm15[idFreq] * gw26 + 1.3e3 * data.groundFm075[idFreq] * pow(gw, 1.3) + 1.16e6);
        double cf = dp * (1 + 3 * w * dp * exp(-sqrt(w * dp))) / (1 + w * dp);
        return new double[]{cf, k, w};
    }


    /**
     * Compute AGroundH
     * @param cnossosPath Cnossos propagation path
     * @param path Cnossos path segment
     * @param attenuationOutput Output of the attenuation computation
     * @param data Parameters of the attenuation computation
     * @param idFreq Frequency index
     * @return homogeneous ground Atktenuation in db
     */
    public static double aGroundH(CnossosPath cnossosPath, SegmentPath path, CnossosAttenuationOutput attenuationOutput, AttenuationParameters data, int idFreq) {
        return aGroundH(cnossosPath, path, attenuationOutput, data, idFreq, false);
    }

    /**
     * Compute  AGroundH
     * @param cnossosPath Cnossos propagation path
     * @param path Cnossos path segment
     * @param attenuationOutput Output of the attenuation computation
     * @param data Parameters of the attenuation computation
     * @param idFreq Frequency index
     * @param forceGPath
     * @return homogeneous ground Attenuation in db
     */
    public static double aGroundH(CnossosPath cnossosPath, SegmentPath path, CnossosAttenuationOutput attenuationOutput,AttenuationParameters data, int idFreq, boolean forceGPath) {
        double[] values = computeCfKValues(cnossosPath, path, data, idFreq, forceGPath);
        double cf = values[0];
        double k = values[1];
        double w = values[2];
        if(attenuationOutput.keepAbsorption && path == cnossosPath.getSRSegment()) {
            attenuationOutput.groundAttenuation.w[idFreq] = w;
            attenuationOutput.groundAttenuation.cf[idFreq] = cf;
        }
        if(path.gPath == 0) {
            return -3;
        }
        double dp = path.dp;
        double gm = forceGPath ? path.gPath : path.gPathPrime;
        double aGroundHMin = -3*(1-gm);
        double zs = path.zsH;
        double zr = path.zrH;
        double aGroundHComputed = -10 * log10(4 * (k*k) / (dp*dp) *
                (zs*zs - sqrt(2 * cf / k) * zs + cf / k) *
                (zr*zr - sqrt(2 * cf / k) * zr + cf / k));
        return max(aGroundHComputed, aGroundHMin);
    }

    //Todo check if the favourable testform should be use instead
    public static double aGroundF(CnossosPath cnossosPath, SegmentPath path, CnossosAttenuationOutput attenuationOutput, AttenuationParameters data, int idFreq) {
        return aGroundF(cnossosPath, path, attenuationOutput, data, idFreq, false);
    }

    /**
     * Compute AGroundF
     * @param cnossosPath Cnossos propagation path
     * @param path Cnossos path segment
     * @param attenuationOutput Output of the attenuation computation
     * @param data Parameters of the attenuation computation
     * @param idFreq Frequency index
     * @param forceGPath
     * @return favourable ground Attenuation in db
     */
    public static double aGroundF(CnossosPath cnossosPath, SegmentPath path, CnossosAttenuationOutput attenuationOutput, AttenuationParameters data, int idFreq, boolean forceGPath) {
        double[] values = computeCfKValues(cnossosPath, path, data, idFreq);
        double cf = values[0];
        double k = values[1];
        double w = values[2];
        if(attenuationOutput.keepAbsorption && path == cnossosPath.getSRSegment()) {
            attenuationOutput.groundAttenuation.w[idFreq] = w;
            attenuationOutput.groundAttenuation.cf[idFreq] = cf;
        }
        double gm = forceGPath ? path.gPath : path.gPathPrime;
        double aGroundFMin = path.testFormH <= 1 ? -3 * (1 - gm) : -3 * (1 - gm) * (1 + 2 * (1 - (1 / path.testFormH)));
        if(path.gPath == 0) {
            return aGroundFMin;
        }
        else {
            double dp = path.dp;
            double zs = path.zsF;
            double zr = path.zrF;
            double aGroundFComputed = -10 * log10(4 * (k*k) / (dp*dp) *
                    (zs*zs - sqrt(2 * cf / k) * zs + cf / k) *
                    (zr*zr - sqrt(2 * cf / k) * zr + cf / k));
            return max(aGroundFComputed, aGroundFMin);
        }
    }

    /**
     * Compute the Attenuation for each frequency with a given sourceId, sourceLi and sourceId
     *
     * @param data Attenuation parameters
     * @param scene Scene with attenuation data
     * @param attenuationOutput Output of the attenuation computation
     * @param exportAttenuationMatrix if true, store intermediate values in attenuationOutput for debugging purpose
     */
    public static void computeCnossosAttenuation(AttenuationParameters data, SceneWithAttenuation scene,
                                                 CnossosAttenuationOutput attenuationOutput, boolean exportAttenuationMatrix) {
        if (data == null) {
            attenuationOutput.aGlobal = new double[0];
            return;
        }
        CnossosPath cnossosPath = attenuationOutput.propagationPath;
        // Compute receiver/source attenuation
        if(exportAttenuationMatrix) {
            attenuationOutput.keepAbsorption = true;
            attenuationOutput.groundAttenuation.init(data.getFrequencies().size());
            attenuationOutput.init(data.getFrequencies().size());
        }

        //ADiv computation
        double[] aDiv = AttenuationCnossos.aDiv(cnossosPath, data);
        //AAtm computation
        double[] aAtm = AttenuationCnossos.aAtm(data.getAlpha_atmo(), cnossosPath.getSRSegment().d);
        //Reflexion computation
        double[] aRef = getARef(cnossosPath, data);
        //For testing purpose
        if(exportAttenuationMatrix) {
            attenuationOutput.aRef = aRef.clone();
        }
        double[] aRetroDiff = new double[data.getFrequencies().size()];
        //ABoundary computation
        double[] aBoundary;
        double[] aGlobalMeteo = new double[data.getFrequencies().size()];
        double[] deltaBodyScreen = new double[data.getFrequencies().size()];

        List<PointPath> ptList = cnossosPath.getPointList();

        Coordinate src = ptList.getFirst().coordinate;
        PointPath pDif = null;
        for (PointPath p : ptList) {
            if (p.type.equals(PointPath.POINT_TYPE.DIFH)) {
                pDif = p;
                break;
            }
        }

        if (pDif != null && !pDif.alphaWall.isEmpty()) {
            // §2.5.6: the vehicle body has an equivalent reflection coefficient Cref that is normally
            // 1 (0 only for open flat-bed freight wagons). A source is a rail source if it carries a
            // HRAIL value (rail sources always do; road/industrial sources never do). Rail sources
            // without an explicit CREF default to 1 per the method; non-rail sources default to 0 so
            // the train-body correction is never applied to them.
            long sourcePk = cnossosPath.cutProfile.getSource().sourcePk;
            boolean isRailSource = scene != null && scene.sourceHRail.containsKey(sourcePk);
            double cref = scene == null ? 0.0
                    : scene.sourceCref.getOrDefault(sourcePk, isRailSource ? 1.0 : 0.0);
            if (cref > 0){
                // Get hRail for this source (rail-specific, default 0.18m)
                // Default is 0.18m (rail above ballast; ballast is considered as ground reference)
                double hRail = scene.sourceHRail.getOrDefault(sourcePk, DEFAULT_H_RAIL);
                int nMax = scene.bodyBarrierMaxReflectionOrder; // maximum reflection order N
                Coordinate rcv = ptList.get(ptList.size() - 1).coordinate;

                // Barrier position in 2D profile (absolute coordinates)
                double db = pDif.coordinate.x;       // dB: horizontal distance source → barrier
                double hb = pDif.coordinate.y;       // absolute Z of barrier top
                Coordinate B = new Coordinate(db, hb);

                // dr = rcv.x = dB + dR (total horizontal distance source → receiver)
                double dr = rcv.x;
                // h0 = altitude of rail top (reference plane for CNOSSOS body barrier): ground under the source
                // plus hRail. The source itself is already hRail + its own height above the ground.
                double h0 = ptList.getFirst().altitude + hRail;
                // hs = source height above rail top (0.5 m for source A, 4 m for source B)
                double hs = src.y - h0;
                // hr = receiver height above rail top
                double hr = rcv.y - h0;
                // hbRel = barrier height above rail top (for the dB ≤ 5·hB condition)
                double hbRel = hb - h0;

                // §2.5.6: "If dB > 5·hB or α(f) > 0,8 no train barrier interaction is taken into
                // account". The interaction therefore still applies at the d_B = 5·h_B boundary,
                // so the gate is ≤ (not <).
                if (db <= 5 * hbRel) {
                    double[] deltaL = new double[data.getFrequencies().size()];
                    for (int idfreq = 0; idfreq < data.getFrequencies().size(); idfreq++) {
                        if (pDif.alphaWall.get(idfreq) < 0.8){

                            double ch = 1.0;
                            double lambda = 340.0 / data.getFrequencies().get(idfreq);
                            double cSecond = 1.0;

                            // --- Pass 1: compute deltaGeo, deltaDif, deltaAbs, deltaRef for each n ---
                            double[] rn = new double[nMax + 1];
                            double[] difN = new double[nMax + 1];  // D_n diffraction values
                            double[][] deltaGeo = new double[nMax + 1][1];
                            double[][] deltaDif = new double[nMax + 1][1];
                            double[][] deltaAbs = new double[nMax + 1][1];
                            double[][] deltaRef = new double[nMax + 1][1];

                            for (int i = 0; i <= nMax; i++) {
                                double di = -2.0 * i * db;  // dn = -2n·dB

                                // (2.5.41) rn = |SnR| — Bug #2 fix: di - dr, not di - (db+dr)
                                // dr already = dB+dR in the 2D profile coordinate system
                                rn[i] = sqrt(pow(di - dr, 2) + pow(hs - hr, 2));

                                // (2.5.40) ΔLgeo,n = 20·lg(r0/rn)
                                deltaGeo[i][0] = 20 * log10(rn[0] / rn[i]);

                                // (2.5.43) δn via Euclidean distances in absolute coordinates
                                Coordinate si = new Coordinate(src.x + di, src.y);
                                double deltai = si.distance(B) + B.distance(rcv) - si.distance(rcv);

                                // (2.5.21) Dn diffraction with C"=1, Ch=1
                                double dif = 0;
                                double testForm = (40.0 / lambda) * cSecond * deltai;
                                if (testForm >= -2) {
                                    dif = 10 * ch * log10(3 + testForm);
                                }
                                difN[i] = dif;

                                // (2.5.42) ΔLdif,n = D0 - Dn
                                deltaDif[i][0] = (i == 0) ? 0 : difN[0] - difN[i];

                                // (2.5.44) ΔLabs,n = 10·n·lg(1-α)
                                deltaAbs[i][0] = 10.0 * i * log10(1 - pDif.alphaWall.get(idfreq));

                                // (2.5.45) ΔLref,n = 10·n·lg(Cref)
                                deltaRef[i][0] = 10.0 * i * log10(cref);
                            }

                            // --- Pass 2: compute retrodiffraction ΔLretrodif,n ---
                            // Bug #5 fix: per (2.5.46), Δretrodif,n,i uses source Sn for ALL i=1..n
                            double[] deltaRetroDif = new double[nMax + 1];
                            deltaRetroDif[0] = 0; // (2.5.46) n=0 case

                            for (int nn = 1; nn <= nMax; nn++) {
                                double dn = -2.0 * nn * db;
                                Coordinate sn = new Coordinate(src.x + dn, src.y);

                                double sumRetrodif = 0;
                                for (int ii = 1; ii <= nn; ii++) {
                                    // Pi at top of the ii-th reflecting surface
                                    Coordinate Pi = new Coordinate(-(2.0 * ii - 1) * db, hb);

                                    // (2.5.47-2.5.48) Equivalent receiver R'
                                    // Bug #3 fix: numerator (dr - dn), not (db + dr - dn)
                                    // Bug #4 fix: work in absolute Z consistently
                                    double hRPrimeAbs = max(rcv.y, h0 + hbRel * (dr - dn) / (db - dn));
                                    Coordinate RcvPrime = new Coordinate(dr, hRPrimeAbs);

                                    // Retrodiffraction δ (negative path difference)
                                    double deltai = -(sn.distance(Pi) + Pi.distance(RcvPrime) - sn.distance(RcvPrime));

                                    double retroDif = 0;
                                    double testForm = (40.0 / lambda) * cSecond * deltai;
                                    if (testForm >= -2) {
                                        retroDif = 10 * ch * log10(3 + testForm);
                                    }
                                    sumRetrodif += retroDif;
                                }
                                // (2.5.46) ΔLretrodif,n = -Σ Δretrodif,n,i
                                deltaRetroDif[nn] = -sumRetrodif;
                            }

                            // --- (2.5.39) LW,eq = 10·lg(Σ 10^(ΔLn/10)) ---
                            for (int i = 0; i <= nMax; i++) {
                                deltaL[idfreq] += dBToW(deltaGeo[i][0] + deltaDif[i][0]
                                        + deltaAbs[i][0] + deltaRef[i][0] + deltaRetroDif[i]);
                            }
                        } else {
                            // Absorbing screen in this band: no correction (0 dB)
                            deltaL[idfreq] = dBToW(0);
                        }
                    }
                    deltaBodyScreen = wToDb(deltaL);
                    if(!Arrays.stream(deltaBodyScreen).allMatch(Double::isFinite)) {
                        throw new IllegalStateException("Infinite attenuation on train body/wall potential gain..");
                    }
                }
            }

        }

        double probability = data.getWindRose().getFavourableProbability(
                attenuationOutput.getCutProfile().getSource().getCoordinate(),
                attenuationOutput.getCutProfile().getReceiver().getCoordinate());
        if(!cnossosPath.isFavourable()) {
            // Homogenous conditions
            if (probability < 1) {
                aBoundary = AttenuationCnossos.aBoundary(cnossosPath, attenuationOutput,data);
                aRetroDiff = AttenuationCnossos.deltaRetrodif(cnossosPath, data);
                for (int idfreq = 0; idfreq < data.getFrequencies().size(); idfreq++) {
                    aGlobalMeteo[idfreq] = -(aDiv[idfreq] + aAtm[idfreq] + aBoundary[idfreq] - aRef[idfreq] + aRetroDiff[idfreq] - deltaBodyScreen[idfreq]); // Eq. 2.5.6
                }
                //For testing purpose
                if(exportAttenuationMatrix) {
                    attenuationOutput.aRetroDiff = aRetroDiff.clone();
                    attenuationOutput.double_aBoundary = aBoundary.clone();
                    attenuationOutput.aGlobalRaw = aGlobalMeteo.clone();
                }
            }
        } else {
            // Favourable conditions
            if (probability > 0) {
                cnossosPath.setFavourable(true);
                attenuationOutput.setMeteoType(MeteoType.FAVOURABLE);
                aBoundary = AttenuationCnossos.aBoundary(cnossosPath, attenuationOutput, data);
                aRetroDiff = AttenuationCnossos.deltaRetrodif(cnossosPath, data);
                for (int idfreq = 0; idfreq < data.getFrequencies().size(); idfreq++) {
                    aGlobalMeteo[idfreq] = -(aDiv[idfreq] + aAtm[idfreq] + aBoundary[idfreq] - aRef[idfreq] + aRetroDiff[idfreq] -deltaBodyScreen[idfreq]); // Eq. 2.5.8
                }
                //For debugging purpose
                if(exportAttenuationMatrix) {
                    attenuationOutput.double_aBoundary = aBoundary.clone();
                    attenuationOutput.aRetroDiff = aRetroDiff.clone();
                    attenuationOutput.aGlobalRaw = aGlobalMeteo.clone();
                }
            }
        }

        //For testing purpose
        if(exportAttenuationMatrix) {
            attenuationOutput.keepAbsorption = true;
            attenuationOutput.aDiv = aDiv.clone();
            attenuationOutput.aAtm = aAtm.clone();
        }

        // Compute attenuation under the atmospheric conditions using the ray direction
        double[] aGlobalMeteoRay = new double[aGlobalMeteo.length];
        if(!cnossosPath.isFavourable()) {
            // compute homogeneous conditions probability from favourable probability
            probability = 1 - probability;
        }
        attenuationOutput.setProbability(probability);
        for (int i = 0; i < aGlobalMeteoRay.length; i++) {
            aGlobalMeteoRay[i] = wToDb(probability * dBToW(aGlobalMeteo[i]));
        }

        // Apply attenuation due to sound direction
        int sourceId = cnossosPath.getCutProfile().getSource().id;
        double sourceLi = cnossosPath.getCutProfile().getSource().li;

        if(scene != null && !scene.isOmnidirectional(sourceId)) {
            double[] frequencies = scene.profileBuilder.frequencyArray.stream().mapToDouble(value -> value).toArray();
            Orientation directivityToPick = attenuationOutput.getCutProfile().getRaySourceReceiverDirectivity();
            double[] attSource = scene.getSourceAttenuation( sourceId,
                    frequencies, Math.toRadians(directivityToPick.yaw),
                    Math.toRadians(directivityToPick.pitch));
            if(exportAttenuationMatrix) {
                attenuationOutput.aSource = attSource;
            }
            aGlobalMeteoRay = sumArray(aGlobalMeteoRay, attSource);
        }

        // For line source, take account of li coefficient
        if(sourceLi > 1.0) {
            for (int i = 0; i < aGlobalMeteoRay.length; i++) {
                aGlobalMeteoRay[i] = wToDb(dBToW(aGlobalMeteoRay[i]) * sourceLi);
            }
        }
        // Keep global attenuation
        attenuationOutput.aGlobal = aGlobalMeteoRay.clone();
        attenuationOutput.aRetroDiff = aRetroDiff;
        attenuationOutput.deltaBodyScreen = deltaBodyScreen;
    }

}
