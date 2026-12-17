/**
 * NoiseModelling is a library capable of producing noise maps. It can be freely used either for research and education, as well as by experts in a professional use.
 * <p>
 * NoiseModelling is distributed under GPL 3 license. You can read a copy of this License in the file LICENCE provided with this software.
 * <p>
 * Official webpage : http://noise-planet.org/noisemodelling.html
 * Contact: contact@noise-planet.org
 */

package org.noise_planet.noisemodelling.propagation.harmonoise;

import org.apache.commons.math3.complex.Complex;
import org.locationtech.jts.algorithm.Angle;
import org.locationtech.jts.algorithm.Intersection;
import org.locationtech.jts.geom.Coordinate;
import org.noise_planet.noisemodelling.pathfinder.profilebuilder.ProfileBuilder;

import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

/**
 * Compute excess attenuation according to Harmonoise propagation model
 * Ref: Salomons, E., Van Maercke, D., Defrance, J.,&amp;De Roo, F. (2011). The Harmonoise sound propagation model.
 * Acta acustica united with acustica, 97(1), 62-74
 * @author Martin Glesser
 */

public class HarmonoiseAttenuation {
    HarmonoiseAttenuationParameters parameters; // Attenuation computation's parameters
    HarmonoiseAttenuationOutput attenuationOutput; // Output of the attenuation computation
    HarmonoiseGroundProfile groundProfile;
    private double[] waveNumber;

    public HarmonoiseAttenuation(HarmonoiseAttenuationParameters parameters, HarmonoiseAttenuationOutput output) {
        this.parameters = parameters;
        this.attenuationOutput = output;
        waveNumber = parameters.getFrequenciesExact()
                .stream()
                .mapToDouble(f -> 2 * Math.PI * f / parameters.getCelerity())
                .toArray();
        this.groundProfile = new HarmonoiseGroundProfile(output.getCutProfile(),
                parameters.getSegmentLengthRatio(),
                parameters.getaMeteo(),
                parameters.getbMeteo(),
                parameters.getCelerity());
    }

    /**
     * Recursive calculation scheme for excess attenuation
     * Ref: section 2.2.3 from Salomons et al.
     */
    public void computeExcessAttenuation() {
        computeExcessAttenuation(0, groundProfile.getNVertices()-1);

    }

    /**
     * Compute the excess attenuation for a ground profile from (secondary) source to (secondary) receiver
     * Ref: section 2.2.3 from Salomons et al.
     *
     * @param iSource index of the (secondary) source
     * @param iReceiver index of the (secondary) receiver
     */
    private void computeExcessAttenuation(int iSource, int iReceiver){
        Coordinate[] vertices = groundProfile.getVertices(iSource, iReceiver);
        double maxDistance = 0;
        int indexMaxDistance = 0;
        for (int i = 1; i < vertices.length - 1; i++) {
            double crossProduct = (vertices[i].x - vertices[0].x) * (vertices[0].y - vertices[vertices.length-1].y)
                    + (vertices[i].y - vertices[0].y) * (vertices[vertices.length-1].x - vertices[0].x);
            if (crossProduct > 0) { // if the current point is above the line crossing the first and last points
                double distance = groundProfile.getPathLengthDifference(iSource, i+iSource, iReceiver); // Eq 5
                if (distance > maxDistance){
                    maxDistance = distance;
                    indexMaxDistance = i;
                }
            }
        }
        if (indexMaxDistance == 0) { // No diffraction point above the line crossing the first and last points
            double[] attenuation = computeGroundAttenuation(iSource, iReceiver);
            attenuationOutput.addGroundAttenuation(attenuation);
        }else {
            Diffraction diffraction = computeDiffraction(vertices[0], vertices[vertices.length-1],
                    vertices[indexMaxDistance]);
            attenuationOutput.addDiffractionAttenuation(diffraction.attenuation);
            computeExcessAttenuation(iSource, iSource + indexMaxDistance);
            computeExcessAttenuation(iSource + indexMaxDistance, iReceiver);
        }
    }

    record Diffraction(double[] attenuation, Complex[] pressure) { }

    /**
     * Compute diffraction attenuation and diffracted sound pressure amplitude
     * Ref: section 2.3 from Salomons et al.
     *
     * @param source source point ("real" or secondary at diffraction edge)
     * @param receiver receiver point ("real" or secondary at diffraction edge)
     * @param point diffraction point
     */
    private Diffraction computeDiffraction(Coordinate source, Coordinate receiver, Coordinate point){
        double sourceAngle = Angle.angle(source, point) + Angle.PI_OVER_2;
        double receiverAngle = - Angle.angle(point, receiver) + Angle.PI_OVER_2;
        double theta = sourceAngle + receiverAngle;
        double pathLengthDiff;
        double directPathLength;
        double distanceToSource = source.distance(point);
        double distanceToReceiver = receiver.distance(point);
        if (theta <= Math.PI) {
            directPathLength = Math.sqrt(Math.pow(distanceToSource, 2)
                    + Math.pow(distanceToReceiver, 2)
                    - 2 * distanceToSource * distanceToReceiver * Math.cos(theta)); // Eq. 10
            pathLengthDiff = - (distanceToSource + distanceToReceiver - directPathLength); // Eq. 9
        } else {
            directPathLength = distanceToSource + distanceToReceiver; // Eq. 12
            double epsilon = Math.sqrt(distanceToSource * distanceToReceiver) / directPathLength * (theta - Math.PI); // Eq. 13
            pathLengthDiff = directPathLength * (1.0/2 * Math.pow(epsilon,2) + 1.0/3 * Math.pow(epsilon,4)); // Eq. 11
        }
        double[] fresnelNumber = parameters.getFrequenciesExact()
                .stream()
                .mapToDouble(f -> 2 * pathLengthDiff / (parameters.getCelerity() / f))
                .toArray(); // Eq.8
        double[] diffractionAttenuation = Arrays.stream(fresnelNumber)
                .map(HarmonoiseAttenuation::fresnelApproximation)
                .toArray();
        Complex[] sphericalPressure = unitSphericalWavePressure(directPathLength);
        Complex[] diffractedPressure = new Complex[diffractionAttenuation.length];
        for (int i = 0; i < waveNumber.length; i++) {
            diffractedPressure[i] = sphericalPressure[i].multiply(Math.pow(10, diffractionAttenuation[i] / 20));
        }
        return new Diffraction(diffractionAttenuation, diffractedPressure);
    }

    /**
     * Return the sound pressure of unit-amplitude harmonic spherical wave
     * p(r) = exp(ikr)/r
     *
     * @param distance radial distance r from the source [m]
     * @return sound pressure p [Pa]
     */
    private Complex[] unitSphericalWavePressure(double distance){
        Complex[] pressure = new Complex[waveNumber.length];
        for (int i = 0; i < waveNumber.length; i++) {
            pressure[i] = new Complex(0,waveNumber[i] * distance).exp().divide(distance);
        }
        return pressure;
    }

    /**
     * Approximation of the diffraction attenuation depending on the Fresnel number
     * Ref: Eq. 7 from Salomons et al.
     *
     * @param fresnelNumber Fresnel Number
     * @return diffraction attenuation
     */
    private static double fresnelApproximation(double fresnelNumber){
        if (fresnelNumber < -0.25) {
            return 0;
        } else if (fresnelNumber < 0) {
            return -6 + 12 * Math.sqrt(-fresnelNumber);
        } else if (fresnelNumber < 0.25) {
            return -6 - 12 * Math.sqrt(fresnelNumber);
        } else if (fresnelNumber < 1) {
            return -8 - 8 * Math.sqrt(fresnelNumber);
        } else {
            return -16 - 10 * Math.log10(fresnelNumber);
        }
    }

    private double[] computeGroundAttenuation(int iSource, int iReceiver) {
        // Pre-computation of the reflexion coefficient necessary to compute the transition frequency
        Complex[][] reflectionCoefficient = new Complex[iReceiver-iSource][waveNumber.length];
        for (int k = iSource; k < iReceiver; k++) {
            reflectionCoefficient[k - iSource] = sphericalWaveReflectionCoefficient(k, iSource, iReceiver);
        }
        // Pre-computing modified fresnel weightings
        double transitionFrequency = transitionFrequency(iSource, iReceiver, reflectionCoefficient);
        double[][] modifiedFresnelWeighting = new double[iReceiver-iSource][waveNumber.length];
        for (int k = iSource; k < iReceiver; k++) {
            modifiedFresnelWeighting[k - iSource] = modifiedFresnelWeighting(k, iSource, iReceiver, transitionFrequency);
        }
        // Computing ground attenuation
        double[] attenuation;
        if (groundProfile.hasConvexSegment(iSource, iReceiver)){
            attenuation = transitionGroundAttenuation(iSource, iReceiver, reflectionCoefficient, modifiedFresnelWeighting,
                    transitionFrequency);
        } else {
            attenuation = concaveGroundAttenuation(iSource, iReceiver, reflectionCoefficient, modifiedFresnelWeighting,
                    transitionFrequency);
        }
        return attenuation;
    }

    /**
     * Compute the ground attenuation resulting from a transition between diffraction and
     * flat ground model for profiles with convex segments
     * Ref: section 2.4.3 from Salomons et al.
     *
     * @param iSource index of the (secondary) source
     * @param iReceiver index of the (secondary) receiver
     * @param reflectionCoefficient spherical wave reflexion coefficient
     * @param modifiedFresnelWeighting modified Fresnel weighting
     * @param transitionFrequency transition frequency
     * @return ground attenuation for profiles with convex segments
     */
    private double[] transitionGroundAttenuation(int iSource, int iReceiver, Complex[][] reflectionCoefficient,
                                             double[][] modifiedFresnelWeighting, double transitionFrequency){
        // Searching for diffraction points below line of sight with the smallest path
        // length difference
        double minDistance = 1e6;
        int iDiffractionEdge = 0;
        for (int k = iSource + 1; k < iReceiver; k++) {
            if( groundProfile.isConvexSegment(k-1, iSource, iReceiver)
                    || groundProfile.isConvexSegment(k, iSource, iReceiver)) {
                double distance = groundProfile.getPathLengthDifference(iSource, k, iReceiver); // Eq 5
                if (distance < minDistance){
                    minDistance = distance;
                    iDiffractionEdge = k;
                }
            }
        }
        // Compute attenuation
        Coordinate source = groundProfile.getVertex(iSource);
        Coordinate receiver = groundProfile.getVertex(iReceiver);
        Coordinate diffractionEdge = groundProfile.getVertex(iDiffractionEdge);
        double[] flatAttenuation = concaveGroundAttenuation(iSource, iReceiver, reflectionCoefficient,
                modifiedFresnelWeighting, transitionFrequency);
        double[] diffractionAttenuation = computeDiffraction(source, receiver, diffractionEdge).attenuation;
        double[] leftAttenuation = computeGroundAttenuation(iSource, iDiffractionEdge);
        double[] rightAttenuation = computeGroundAttenuation(iDiffractionEdge, iReceiver);
        double[] groundAttenuation = new double[waveNumber.length];
        for (int i = 0; i < waveNumber.length; i++) {
            int finalI = i;
            double[] weightings = Arrays.stream(modifiedFresnelWeighting)
                    .mapToDouble(w -> w[finalI])
                    .toArray();
            double chi = balanceFactor(iSource, iDiffractionEdge, iReceiver, 2 * Math.PI / waveNumber[i],
                    weightings);
            double belowLOSAttenuation = diffractionAttenuation[i] + leftAttenuation[i] + rightAttenuation[i];
            groundAttenuation[i] = chi * belowLOSAttenuation + (1-chi) * flatAttenuation[i];
        }
        return groundAttenuation;
    }

    /**
     * Balance between flat attenuation and attenuation below line of sight
     * Implements Eq. 64 from Salomons et al. at a given frequency
     *
     * @param iSource index of the (secondary) source
     * @param iPoint index of the diffraction point
     * @param iReceiver index of the (secondary) receiver
     * @param wavelength wavelength
     * @param modifiedFresnelWeighting modified Fresnel weighting
     * @return factor chi
     */
    private double balanceFactor(int iSource, int iPoint, int iReceiver, double wavelength,
                                 double[] modifiedFresnelWeighting){
        // Salomons et al. version
        double pathLengthDiff = groundProfile.getPathLengthDifference(iSource, iPoint, iReceiver);
        double factor1 = 0;
        double fresnelWeightingSum = 0;
        for (int k = iSource; k < iReceiver; k++) {
            double deltaSpecular = groundProfile.getImageVertex(iSource, k).distance(groundProfile.getVertex(iReceiver))
                    - groundProfile.getVertex(iSource).distance(groundProfile.getVertex(iReceiver));
            factor1 += modifiedFresnelWeighting[k-iSource] * (deltaSpecular);
            fresnelWeightingSum += modifiedFresnelWeighting[k-iSource];
        }
        double deltaSpecularAverage = factor1 / fresnelWeightingSum;
        double chi1 = lowpassFilter((deltaSpecularAverage - pathLengthDiff) / (wavelength/8));
        double chi2 = lowpassFilter(pathLengthDiff / (wavelength/64));
        return chi2 + (1-chi1) * (1-chi2);

        // C++ implementation version (degrades the unit test results)
//        double pathLengthDiff = groundProfile.getPathLengthDifference(iSource, iPoint, iReceiver);
//        double factor1 = 0;
//        double factor2 = 0;
//        double fresnelWeightingSum = 0;
//        for (int k = iSource; k < iReceiver; k++) {
//            double deltaSpecular = groundProfile.getImageVertex(iSource, k).distance(groundProfile.getVertex(iReceiver))
//                    - groundProfile.getVertex(iSource).distance(groundProfile.getVertex(iReceiver));
//            if( groundProfile.isConvexSegment(k, iSource, iReceiver)){
//                deltaSpecular = -deltaSpecular;
//            }
//            factor1 += modifiedFresnelWeighting[k-iSource] * (deltaSpecular);
//            factor2 += modifiedFresnelWeighting[k-iSource] * (deltaSpecular) * (deltaSpecular);
//            fresnelWeightingSum += modifiedFresnelWeighting[k-iSource];
//        }
//        if( fresnelWeightingSum > 0){
//            factor1 = factor1 / fresnelWeightingSum;
//            factor2 = factor2 / fresnelWeightingSum;
//            factor1 = Math.sqrt( Math.max( 0.0, factor2 - factor1*factor1));
//        }
//        double deltaSpecularAverage = factor1;
//        double chi1 = lowpassFilter((deltaSpecularAverage) / (wavelength/8));
//        double tau2 = pathLengthDiff / (wavelength/128);
//        double chi2 = Math.exp(-tau2) / Math.pow(1 + Math.sqrt(tau2), 1.0/3);
//        return 1- (chi1 * (1-chi2));
    }

    /**
     * Lowpass filter
     *
     * @param x input parameter
     * @return output parameter
     */
    private double lowpassFilter(double x) {
        if (x > 0) {
            return 1 - Math.exp(-1/(x*x));
        } else {
            return 1.0;
        }
    }

    /**
     * Compute the ground attenuation for profiles without convex segments
     * Ref: section 2.4.1 from Salomons et al.
     *
     * @param iSource index of the (secondary) source
     * @param iReceiver index of the (secondary) receiver
     * @param reflectionCoefficient spherical wave reflexion coefficient
     * @param modifiedFresnelWeighting modified Fresnel weighting
     * @param transitionFrequency transition frequency
     * @return ground attenuation for profiles without convex segments
     */
    private double[] concaveGroundAttenuation(int iSource, int iReceiver, Complex[][] reflectionCoefficient,
                                          double[][] modifiedFresnelWeighting, double transitionFrequency){
        // Initialization
        Complex[][] geometricalWeightingFactor = new Complex[iReceiver-iSource][waveNumber.length];
        double[][] coherenceFactor = new double[iReceiver-iSource][waveNumber.length];
        double[] nw = new double[waveNumber.length];
        Arrays.fill(nw, 0);
        // Computation
        List<Double> frequency = parameters.getFrequenciesExact();
        for (int k = iSource; k < iReceiver; k++) {
            geometricalWeightingFactor[k - iSource] = geometricalWeightingFactor(k, iSource, iReceiver);
            coherenceFactor[k - iSource] = coherenceFactor(k, iSource, iReceiver);
            for (int iFreq = 0; iFreq < waveNumber.length; iFreq++) {
                nw[iFreq] = nw[iFreq] + modifiedFresnelWeighting[k - iSource][iFreq];
            }
        }
        double[] concaveGroundAttenuation = new double[waveNumber.length];
        double[] flatAttenuation = flatGroundAttenuation(geometricalWeightingFactor, reflectionCoefficient,
                coherenceFactor,modifiedFresnelWeighting);
        double[] valleyAttenuation = valleyGroundAttenuation(geometricalWeightingFactor, reflectionCoefficient,
                coherenceFactor, modifiedFresnelWeighting);
        for (int i = 0; i < frequency.size(); i++) {
            double xg = nw[i] / Math.sqrt(1 + Math.pow(frequency.get(i) / transitionFrequency, 2));
            double fg = lowpassFilter(xg);
            concaveGroundAttenuation[i] = fg * flatAttenuation[i] + (1- fg) * valleyAttenuation[i];
        }
        return concaveGroundAttenuation;
    }

    /**
     * Return the ground attenuation of a (sub)profile for relatively flat ground
     * Ref: Eq. 19 and 20 from Salomons et al.
     *
     * @param geometricalWeightingFactor geometrical weighting factors for all segments of the (sub)profile
     * @param coherenceFactor coherence factor for all segments of the (sub)profile
     * @param modifiedFresnelWeighting modified Fresnel weighing for all segments of the (sub)profile
     * @return round attenuation for relatively flat ground
     */
    private double[] flatGroundAttenuation(Complex[][] geometricalWeightingFactor,
                                           Complex[][] reflectionCoefficient, double[][] coherenceFactor,
                                           double[][] modifiedFresnelWeighting) {
        int nbSeg = geometricalWeightingFactor.length;
        int nbFreq = geometricalWeightingFactor[0].length;
        double[] flatGroundAttenuation = new double[nbFreq];
        Arrays.fill(flatGroundAttenuation, 0);
        for (int iFreq = 0; iFreq < nbFreq; iFreq++) {
            for (int iSeg = 0; iSeg < nbSeg; iSeg++) {
                flatGroundAttenuation[iFreq] = flatGroundAttenuation[iFreq]
                        + modifiedFresnelWeighting[iSeg][iFreq]
                        * 10 * Math.log10(
                            Math.pow(
                                    reflectionCoefficient[iSeg][iFreq]
                                            .multiply(geometricalWeightingFactor[iSeg][iFreq])
                                            .multiply(coherenceFactor[iSeg][iFreq])
                                            .add(1).abs(),2
                            ) + Math.pow(
                                    reflectionCoefficient[iSeg][iFreq]
                                            .multiply(geometricalWeightingFactor[iSeg][iFreq])
                                            .abs(),2
                            ) * (1 - Math.pow(coherenceFactor[iSeg][iFreq],2))
                        );
            }
        }
        return flatGroundAttenuation;
    }

    /**
     * Return the ground attenuation of a (sub)profile for valley-shaped terrain
     * Ref: Eq. 21 from Salomons et al.
     *
     * @param geometricalWeightingFactor geometrical weighting factors for all segments of the (sub)profile
     * @param coherenceFactor coherence factor for all segments of the (sub)profile
     * @param modifiedFresnelWeighting modified Fresnel weighing for all segments of the (sub)profile
     * @return round attenuation for valley-shaped terrain
     */
    private double[] valleyGroundAttenuation(Complex[][] geometricalWeightingFactor, Complex[][] reflectionCoefficient,
                                             double[][] coherenceFactor, double[][] modifiedFresnelWeighting) {
        int nbSeg = geometricalWeightingFactor.length;
        int nbFreq = geometricalWeightingFactor[0].length;
        Complex[] sum1 = new Complex[nbFreq];
        Arrays.fill(sum1, new Complex(0));
        double[] sum2 = new double[nbFreq];
        Arrays.fill(sum2, 0);
        for (int iSeg = 0; iSeg < nbSeg; iSeg++) {
            for (int iFreq = 0; iFreq < nbFreq; iFreq++) {
                sum1[iFreq] = sum1[iFreq].add(
                        reflectionCoefficient[iSeg][iFreq]
                        .multiply(geometricalWeightingFactor[iSeg][iFreq])
                        .multiply(coherenceFactor[iSeg][iFreq])
                        .multiply(modifiedFresnelWeighting[iSeg][iFreq])
                );
                sum2[iFreq] += Math.pow((reflectionCoefficient[iSeg][iFreq]
                                .multiply(geometricalWeightingFactor[iSeg][iFreq])).abs(),2)
                        * (1 - Math.pow(coherenceFactor[iSeg][iFreq],2))
                        * modifiedFresnelWeighting[iSeg][iFreq];
            }
        }
        return IntStream.range(0, nbFreq)
                .mapToDouble(i -> 10 * Math.log10(Math.pow((sum1[i].add(1)).abs(),2) + sum2[i]))
                .toArray();
    }

    /**
     * Compute the spherical wave reflection coefficient
     * Ref: "Spherical-wave reflection coefficient" subsection of section 2.4.1 from Salomons et al.
     * Ref: K. Attenborough, K. M. Li, and K. Horoshenkov, Predicting Outdoor Sound. Taylor &amp; Francis, 2006.
     * doi: 10.1201/9781482295023. (section 2.3)
     *
     * @param iSeg index of the first index of the reflection plane segment
     * @param iSource index of the (secondary) source
     * @param iReceiver index of the (secondary) receiver
     * @return spherical wave reflection coefficient
     */
    private Complex[] sphericalWaveReflectionCoefficient(int iSeg, int iSource, int iReceiver){
        List<Double> frequencies = parameters.getFrequenciesExact();
        return sphericalWaveReflectionCoefficient(iSeg, iSource, iReceiver, frequencies);
    }

    /**
     * Compute the spherical wave reflection coefficient for specific frequencies
     * Ref: "Spherical-wave reflection coefficient" subsection of section 2.4.1 from Salomons et al.
     * Ref: K. Attenborough, K. M. Li, and K. Horoshenkov, Predicting Outdoor Sound. Taylor &amp; Francis, 2006.
     * doi: 10.1201/9781482295023. (section 2.3)
     *
     * @param iSeg index of the first index of the reflection plane segment
     * @param iSource index of the (secondary) source
     * @param iReceiver index of the (secondary) receiver
     * @param frequencies frequency axis
     * @return spherical wave reflection coefficient
     */
    private Complex[] sphericalWaveReflectionCoefficient(int iSeg, int iSource, int iReceiver, List<Double> frequencies){
        double angle = groundProfile.getReflexionAngle(iSeg, iSource, iReceiver);
        double distance;
        // In case of convex segment, source/receiver is replaced by its image
        if (groundProfile.isConvexSegment(iSeg, iSource, iReceiver)) {
            distance = groundProfile.getVertex(iSource).distance(groundProfile.getVertex(iReceiver));
        } else {
            distance = groundProfile.getImageVertex(iSource, iSeg).distance(groundProfile.getVertex(iReceiver));
        }
        // Salomons et al.
        double hm = (Math.abs(groundProfile.getLocalOrdinate(iSource, iSeg))
                + Math.abs(groundProfile.getLocalOrdinate(iReceiver, iSeg))) / 2;
        // C++ implementation (no/small impact on unit tests)
//        double hm = Math.max(Math.abs(groundProfile.getLocalOrdinate(iSource, iSeg)),
//                Math.abs(groundProfile.getLocalOrdinate(iReceiver, iSeg))) / 2;
        Complex[] groundImpedance = groundProfile.getGroundImpedance(iSeg, frequencies);
        Complex[] reflectionCoefficient = new Complex[frequencies.size()];
        for (int i = 0; i < frequencies.size(); i++) {
            Complex z = groundImpedance[i].multiply(Math.cos(angle));
            Complex planeWaveReflectionCoefficient = z.subtract(1).divide(z.add(1));
            double kr = waveNumber[i] * distance;
            Complex admittance = groundImpedance[i].reciprocal();
            Complex numericalDistance = new Complex(0.5, 0.5).multiply(Math.sqrt(kr))
                    .multiply(admittance.add(Math.cos(angle)));
            // Salomons et al.
            double hG = parameters.celerity / frequencies.get(i) / 32;
            // C++ implementation (no/small impact on unit tests)
//            double hG = scene.defaultCnossosParameters.celerity / frequencies.get(i) / 16;
            double nG = 1 - 0.7 * Math.exp(-hm / hG);
            reflectionCoefficient[i] = boundaryLossFactor(numericalDistance).pow(nG)
                    .multiply(new Complex(1).subtract(planeWaveReflectionCoefficient))
                    .add(planeWaveReflectionCoefficient);
        }
        return reflectionCoefficient;
    }

    /**
     * Compute the boundary loss factor F(w)
     * Ref: K. Attenborough, K. M. Li, and K. Horoshenkov, Predicting Outdoor Sound. Taylor &amp; Francis, 2006.
     * doi: 10.1201/9781482295023. (section 2.3)
     *
     * @param w numerical distance
     * @return boundary loss factor
     */
    public static Complex boundaryLossFactor(Complex w){
        double x = w.getReal();
        double y = w.getImaginary();
        // Compute z = exp(-w^2) * erfc(-iw) for different value of the numerical distance
        Complex z;
        if ( Math.abs(x) > 3.9 || Math.abs(y) > 3){
            if ( Math.abs(x) > 6. || Math.abs(y) > 6.) {
                z = new Complex(0, 1).multiply(w)
                        .multiply(
                                w.pow(2).subtract(0.2752551).reciprocal().multiply(0.5124242)
                                .add(w.pow(2).subtract(2.724745).reciprocal().multiply(0.05176536))
                        );
            } else {
                z = new Complex(0, 1).multiply(w)
                        .multiply(
                                w.pow(2).subtract(0.1901635).reciprocal().multiply(0.461313500)
                                .add(w.pow(2).subtract(1.7844927).reciprocal().multiply(0.099992160))
                                .add(w.pow(2).subtract(5.5253437).reciprocal().multiply(0.002883894))
                        );
            }
        } else {
            double h = 0.8;
            double a1 = Math.cos(2 * x * y);
            double b1 = Math.sin(2 * x * y);
            double c1 = Math.exp(-2 * y * Math.PI / h) - Math.cos(2 * x * Math.PI / h);
            double d1 = Math.sin(2 * x * Math.PI / h);
            double cd = c1*c1 + d1*d1;
            double p = 1;
            double q = 1;
            if (cd != 0){
                double expArgument = -(Math.pow(x, 2) + 2 * y * Math.PI / h - Math.pow(y, 2));
                p = 2 * Math.exp(expArgument) * (a1 * c1 - b1 * d1) / cd;
                q = 2 * Math.exp(expArgument) * (a1 * d1 + b1 * c1) / cd;
            }
            double eh = Math.pow(10, -6);
            double h1 = 0;
            double h2 = 0;
            for (int n=1; n<=5; n++){
                double x1 = (y*y+x*x+n*n*h*h);
                double x2 = (y*y-x*x+n*n*h*h);
                double x3 = (y*y+x*x-n*n*h*h);
                double denominator = x2 * x2 + 4 * y * y * x * x;
                double numeratorFactor = Math.exp(-1 * (n * n) * h * h);
                h1 += numeratorFactor * x1 / denominator;
                h2 += numeratorFactor * x3 / denominator;
            }
            double denominator = Math.PI * (x * x + y * y);
            double k1 = h*y / denominator + 2*y*h*h1/Math.PI - y*eh/Math.PI;
            double k2 = h*x / denominator + 2*x*h*h2/Math.PI + x*eh/Math.PI;
            if (y < Math.PI/h)
            {
                k1 += p;
                k2 -= q;
            }
            if (y == Math.PI/h)
            {
                k1 += 0.5 * p;
                k2 -= 0.5 * q;
            }
            z = new Complex (k1, k2) ;
        }
        // return boundary loss factor
        return w.multiply(new Complex(0,1).multiply(Math.sqrt(Math.PI))).multiply(z).add(1);
    }

    /**
     * Compute the geometrical weighting factor corresponding to a segment
     * Ref: "Geometrical weighting factor" subsection of section 2.4.1 from Salomons et al.
     *
     * @param iSeg index of the first index of the segment
     * @param iSource index of the (secondary) source
     * @param iReceiver index of the (secondary) receiver
     * @return geometrical weighting factor
     */
    private Complex[] geometricalWeightingFactor(int iSeg, int iSource, int iReceiver) {
        int nFreq = waveNumber.length;
        int lastVertex = groundProfile.getNVertices() - 1;
        Coordinate realSource = groundProfile.getVertex(0);
        Coordinate realSourceImage = groundProfile.getImageVertex(0, iSeg);
        Coordinate realReceiver = groundProfile.getVertex(lastVertex);
        // In case of convex segment, source/receiver is replaced by its image and the specular
        // reflection point is considered as diffraction point
        Complex[] pSpecImage = new Complex[nFreq];
        Complex[] pSpec = new Complex[nFreq];
        if (groundProfile.isConvexSegment(iSeg, iSource, iReceiver)) {
            Coordinate specularReflectionPoint = Intersection.intersection(groundProfile.getGroundVertex(iSeg),
                    groundProfile.getGroundVertex(iSeg + 1), realSource, realReceiver);
            Coordinate realReceiverImage = groundProfile.getImageVertex(lastVertex, iSeg);
            pSpecImage = computeDiffraction(realSource, realReceiverImage, specularReflectionPoint).pressure;
            pSpec = computeDiffraction(realSource, realReceiver, specularReflectionPoint).pressure;
            if (groundProfile.getLocalOrdinate(iSource, iSeg) < 0) {
                realSource = groundProfile.getImageVertex(0, iSeg);
                realSourceImage = groundProfile.getVertex(0);
            } else {
                realReceiver = groundProfile.getImageVertex(lastVertex, iSeg);
            }
        } else {
            Arrays.fill(pSpecImage, new Complex(1));
            Arrays.fill(pSpec, new Complex(1));
        }
        Complex[] pImage = new Complex[nFreq];
        Complex[] p = new Complex[nFreq];
        if (iSource == 0 && iReceiver == lastVertex){ // Case 1 no diffraction
            pImage = unitSphericalWavePressure(realSourceImage.distance(realReceiver));
            p = unitSphericalWavePressure(realSource.distance(realReceiver));
        } else {
            Coordinate secondarySource = groundProfile.getVertex(iSource);
            Coordinate secondaryReceiver = groundProfile.getVertex(iReceiver);
            if (iSource == 0 && iReceiver < lastVertex) { // Case 2 diffraction on the receiver side only
                pImage = computeDiffraction(realSourceImage, realReceiver, secondaryReceiver).pressure;
                p = computeDiffraction(realSource, realReceiver, secondaryReceiver).pressure;
            } else if (iSource > 0 && iReceiver == lastVertex) { // Case 3 diffraction on the source side only
                Coordinate receiverImage = groundProfile.getImageVertex(lastVertex, iSeg);
                pImage = computeDiffraction(realSource, receiverImage, secondarySource).pressure;
                p = computeDiffraction(realSource, realReceiver, secondarySource).pressure;
            } else { // Case 4 diffraction on both sides
                Coordinate secondarySourceImage = groundProfile.getImageVertex(iSource, iSeg);
                Coordinate secondaryReceiverImage = groundProfile.getImageVertex(iReceiver, iSeg);
                Complex[] pImage1 = computeDiffraction(realSource, secondaryReceiverImage, secondarySource).pressure;
                Complex[] p1 = computeDiffraction(realSource, secondaryReceiver, secondarySource).pressure;
                Complex[] pImage2 = computeDiffraction(secondarySourceImage, realReceiver, secondaryReceiver).pressure;
                Complex[] p2 = computeDiffraction(secondarySource, realReceiver, secondaryReceiver).pressure;
                for (int i = 0; i < nFreq; i++) {
                    pImage[i] = pImage1[i].multiply(pImage2[i]);
                    p[i] = p1[i].multiply(p2[i]);
                }
            }
        }
        Complex[] weightingFactor = new Complex[nFreq];
        for (int i = 0; i < nFreq; i++) {
            weightingFactor[i] = pImage[i].divide(p[i]).multiply(pSpecImage[i].divide(pSpec[i]));
        }
        return weightingFactor;
    }

    /**
     * Compute the coherence factor corresponding to a segment
     * Ref: "Coherence factor" subsection of section 2.4.1 from Salomons et al.
     *
     * @param iSeg index of the first index of the segment
     * @param iSource index of the (secondary) source
     * @param iReceiver index of the (secondary) receiver
     * @return coherence factor
     */
    private double[] coherenceFactor(int iSeg, int iSource, int iReceiver){
        Coordinate source = groundProfile.getVertex(iSource);
        Coordinate sourceImage = groundProfile.getImageVertex(iSource, iSeg);
        Coordinate receiver = groundProfile.getVertex(iReceiver);
        // In case of convex segment, source/receiver is replaced by its image
        if (groundProfile.isConvexSegment(iSeg, iSource, iReceiver)) {
            if (groundProfile.getLocalOrdinate(iSource, iSeg) < 0) {
                source = groundProfile.getImageVertex(iSource, iSeg);
                sourceImage = groundProfile.getVertex(iSource);
            } else {
                receiver = groundProfile.getImageVertex(iReceiver, iSeg);
            }
        }
        double sourceHeight = groundProfile.getLocalOrdinate(iSource, iSeg) ;
        double receiverHeight = groundProfile.getLocalOrdinate(iReceiver, iSeg);
        if(parameters.isFrequencyAveragingOnly()){
            parameters.setStdHr(0);
            parameters.setStdHs(0);
        }
        // Standard deviation of the frequency integration
        List<Integer> frequencies = parameters.getFrequencies();
        double bandwidth = 1./3;
        if (frequencies.size() > 1) { // Fallback to 1/3 oct. in case of single frequency computation
            if (frequencies.get(1) == 2 * frequencies.getFirst()) {
                bandwidth = 1;
            }
        }
        double stdFTerm = Math.pow((Math.pow(2, bandwidth/2) - Math.pow(2, -bandwidth/2)) / 3, 2);
        // Standard deviation of the sound speed fluctuations (considered in coherence factor cb below)
        double stdTermC0 = 0;
        // Standard deviation of the source-receiver distance
        double stdDTerm = 0;
        // Standard deviation of the source and receiver heights
        double stdHsTerm = 0;
        if (!parameters.isFrequencyAveragingOnly() && iSource == 0){ // The source of the portion of profile is the real source
            if (sourceHeight == 0){
                stdHsTerm = 1;
            } else {
                stdHsTerm = Math.min(1, Math.pow(parameters.getStdHs() / sourceHeight, 2));
            }
        }
        double stdHrTerm = 0;
        if (!parameters.isFrequencyAveragingOnly() && iReceiver == groundProfile.getNVertices()-1){ // The source of the portion of profile is the real source
            if (receiverHeight == 0) {
                stdHrTerm = 1;
            } else {
                stdHrTerm = Math.min(1, Math.pow(parameters.getStdHr() / receiverHeight, 2));
            }
        }
        // Standard deviation of the phase difference's fluctuation
        double pathLengthDiff = sourceImage.distance(receiver) - source.distance(receiver);
        double stdPhaseTerm = stdFTerm + stdTermC0 + stdDTerm + stdHsTerm + stdHrTerm;
        double[] stdPhase = Arrays.stream(waveNumber).map(k -> Math.sqrt(stdPhaseTerm) * k * pathLengthDiff).toArray();
        // coherence factor Ca
        double[] ca = Arrays.stream(stdPhase).map(s -> Math.exp(-0.5 * s * s )).toArray();
        if (parameters.isFrequencyAveragingOnly()){
            return ca;
        } else {
            // coherence factor Cb
            double rho;
            if (sourceHeight == 0 && receiverHeight == 0) {
                rho = 0;
            } else {
                rho = sourceHeight * receiverHeight / (sourceHeight + receiverHeight);
            }
            double[] cb = new double[waveNumber.length];
            for (int i = 0; i < waveNumber.length; i++) {
                cb[i] = Math.exp(-3.0 / 8 * 0.364 * parameters.getGammaT() * waveNumber[i] * waveNumber[i]
                        * Math.pow(Math.abs(rho), 5.0 / 3) * source.distance(receiver));
            }
            return IntStream.range(0, ca.length).mapToDouble(i -> ca[i] * cb[i]).toArray();
        }
    }

    record FresnelEllipseDimension(double center, double semiMajorAxis) { }

    /**
     * Computes the Fresnel ellipse center and semi major axis for a Fresnel parameter of 8
     * Ref: "Fresnel weighting" subsection of section 2.4.2 from Salomons et al.
     *
     * @param iSeg index of the first index of the segment
     * @param iSource index of the (secondary) source
     * @param iReceiver index of the (secondary) receiver
     * @param iFreq index of the frequency
     * @return FresnelEllipseDimension record with center and semi major axis
     */
    private FresnelEllipseDimension fresnelEllipse(int iSeg, int iSource, int iReceiver, int iFreq){
        return fresnelEllipse(iSeg, iSource, iReceiver, iFreq, 8);
    }

    /**
     * Computes the Fresnel ellipse center and semi major axis
     * Ref: "Fresnel weighting" subsection of section 2.4.2 from Salomons et al.
     *!
     * @param iSeg index of the first index of the segment
     * @param iSource index of the (secondary) source
     * @param iReceiver index of the (secondary) receiver
     * @param iFreq index of the frequency
     * @param fresnelParam Fresnel parameter
     * @return FresnelEllipseDimension record with center and semi major axis
     */
    private FresnelEllipseDimension fresnelEllipse(int iSeg, int iSource, int iReceiver, int iFreq, double fresnelParam){
        double dsr = groundProfile.getLocalAbscissa(iReceiver, iSeg, iSource);
        double localSourceHeight = groundProfile.getLocalOrdinate(iSource, iSeg);
        double localReceiverHeight = groundProfile.getLocalOrdinate(iReceiver, iSeg);
        // Use image source or receiver in case of convex segment
        if (groundProfile.isConvexSegment(iSeg, iSource, iReceiver)){
            localReceiverHeight = Math.abs(localReceiverHeight);
            localSourceHeight = Math.abs(localSourceHeight);
        }
        double _term = Math.sqrt(Math.pow(localSourceHeight + localReceiverHeight, 2) + Math.pow(dsr, 2));
        double d = 2 * Math.PI / waveNumber[iFreq] / fresnelParam + _term; // Eq. 41
        double denominator = Math.pow(d, 2) - Math.pow(dsr, 2);
        double center = dsr / 2 * (1 + ( Math.pow(localSourceHeight,2) - Math.pow(localReceiverHeight,2))
                / denominator );
        double dsSquare = Math.pow(center, 2) + Math.pow(localSourceHeight,2);
        double drSquare = Math.pow(dsr - center, 2) + Math.pow(localReceiverHeight,2);
        double semiMajorAxis = 0.5 * Math.sqrt(
                (Math.pow(d,4) + Math.pow(dsSquare - drSquare, 2) - 2 * Math.pow(d,2) * (dsSquare + drSquare))
                        / denominator);
        return new FresnelEllipseDimension(center, semiMajorAxis);
    }

    /**
     * Fresnel weighting function used for Fresnel weighting
     * Ref: Eq. 45 from Salomons et al.
     *
     * @param x input parameter
     * @return Fresnel weighting
     */
    private double fresnelFunction(double x){
        double output;
        if (x <= -1){
            output = 0;
        } else if (x >= 1){
            output = 1;
        } else {
            output = 1.0 - 1.0/Math.PI * (Math.acos(x) - x * Math.sqrt(1.0 - Math.pow(x, 2)));
        }
        return output;
    }

    /**
     * Computes the Fresnel weightings of a ground segment at a given frequency
     * Ref: "Fresnel weighting" subsection of section 2.4.2 from Salomons et al.
     *
     * @param iSeg index of the first index of the segment
     * @param iSource index of the (secondary) source
     * @param iReceiver index of the (secondary) receiver
     * @param xi1 input parameter of the Fresnel function
     * @param xi2 input parameter of the Fresnel function
     */
    private double fresnelWeighting(int iSeg, int iSource, int iReceiver, double xi1, double xi2){
        double f1;
        double f2;
        if (iSeg == iSource){
            f1 = 0;
        } else {
            f1 = fresnelFunction(xi1);
        }
        if (iSeg+1 == iReceiver){
            f2 = 1;
        } else {
            f2 = fresnelFunction(xi2);
        }
        return f2 - f1;
    }

    /**
     * Return the frequency dependant modified Fresnel weightings for a given (sub)profile
     * Ref: "Modified Fresnel weighting" subsection of section 2.4.2 from Salomons et al.
     *
     * @param iSeg index of the ground segment
     * @param iSource index of the (secondary) source
     * @param iReceiver index of the (secondary) receiver
     * @param transitionFrequency transition frequency
     * @return modified Fresnel weightings
     */
    private double[] modifiedFresnelWeighting(int iSeg, int iSource, int iReceiver, double transitionFrequency){
        double localSourceHeight = groundProfile.getLocalOrdinate(iSource, iSeg);
        double localReceiverHeight = groundProfile.getLocalOrdinate(iReceiver, iSeg);
        // Use image source or receiver in case of convex segment
        if (groundProfile.isConvexSegment(iSeg, iSource, iReceiver)){
            localReceiverHeight = Math.abs(localReceiverHeight);
            localSourceHeight = Math.abs(localSourceHeight);
        }
        double dsr = groundProfile.getLocalAbscissa(iReceiver, iSeg, iSource);
        double dsp;
        if (localSourceHeight <= 0 && localReceiverHeight <= 0){
            dsp = dsr/2;
        } else {
            dsp = dsr * localSourceHeight / (localSourceHeight + localReceiverHeight);
        }
        List<Double> frequency = parameters.getFrequenciesExact();
        double[] nf = frequency.stream()
                .mapToDouble(f -> 32 * (1 - Math.exp(-Math.pow(transitionFrequency,2)/Math.pow(f,2))))
                .toArray();
        double[] modifiedWeighting = new double[frequency.size()];
        FresnelEllipseDimension dimension;
        double alpha, dc, xiC, xi1, xi2, xi1Prim, xi2Prim;
        for (int i = 0; i < frequency.size(); i++) {
            dimension = fresnelEllipse(iSeg, iSource, iReceiver, i, nf[i]);
            alpha = Math.pow((1 + Math.pow(frequency.get(i) / transitionFrequency, 2)), -1);
            dc = alpha * dimension.center + (1 - alpha) * dsp;
            xiC = (dc - dimension.center) / dimension.semiMajorAxis;
            xi1 = (groundProfile.getLocalAbscissa(iSeg, iSeg, iSource) - dimension.center) / dimension.semiMajorAxis;
            xi2 = (groundProfile.getLocalAbscissa(iSeg+1, iSeg, iSource) - dimension.center) / dimension.semiMajorAxis;
            xi1Prim = (xi1 - xiC) / (1 - xi1*xiC);
            xi2Prim = (xi2 - xiC) / (1 - xi2*xiC);
            modifiedWeighting[i] = fresnelWeighting(iSeg, iSource,iReceiver, xi1Prim, xi2Prim);
        }
    return modifiedWeighting;
    }

    /**
     * Return, for a given (sub)profile and reflection plane, the phase difference between direct and reflected sound
     * Ref: Eq. 57 from Salomons et al.
     *
     * @param iSeg index of the reflection plane segment
     * @param iSource index of the (secondary) source
     * @param iReceiver index of the (secondary) receiver
     * @param iFreq index of the frequency
     * @param reflectionCoefficient spherical wave reflexion coefficient
     * @return phase difference
     */
    private double phaseDifference(int iSeg, int iSource, int iReceiver, int iFreq, Complex reflectionCoefficient){
        Coordinate source = groundProfile.getVertex(iSource);
        Coordinate receiver = groundProfile.getVertex(iReceiver);
        Coordinate imageSource = groundProfile.getImageVertex(iSource, iSeg);
        double pathDifference = imageSource.distance(receiver) - source.distance(receiver);
        // The c++ implementation considers convex segments for the determination of the
        // transition frequency
        if (groundProfile.isConvexSegment(iSeg, iSource, iReceiver)){
            pathDifference = -pathDifference;
        }
        return reflectionCoefficient.getArgument() +
                waveNumber[iFreq] * pathDifference;
    }

    /**
     * Return the transition frequency for a given (sub)profile
     * Eq. 53 to 58 from Salomons et al.
     *
     * @param iSource index of the (secondary) source
     * @param iReceiver index of the (secondary) receiver
     * @return transition frequency
     */
    double transitionFrequency(int iSource, int iReceiver, Complex[][] reflectionCoefficient){
        List<Double> frequency = parameters.getFrequenciesExact();
        double[] wavenumberInitial = waveNumber.clone();
        // In case of single frequency computation, force 1/3 oct. spectrum for the transition frequency computation
        if (frequency.size() == 1){
            frequency = Arrays.stream(ProfileBuilder.DEFAULT_FREQUENCIES_EXACT_THIRD_OCTAVE).toList();
            waveNumber = frequency
                    .stream()
                    .mapToDouble(f -> 2 * Math.PI * f / parameters.getCelerity())
                    .toArray();
            // compute reflexion coefficient for the whole spectrum
            reflectionCoefficient = new Complex[iReceiver-iSource][frequency.size()];
            for (int k = iSource; k < iReceiver; k++) {
                reflectionCoefficient[k - iSource] = sphericalWaveReflectionCoefficient(k, iSource, iReceiver, frequency);
            }
        }
        double fMin = 0;
        double fMax = 0;
        double maxPhaseDiff = 0;
        double phaseDiffPrevious;
        double phaseDiff;
        FresnelEllipseDimension dimension;
        for (int i = 0; i < frequency.size(); i++) {
            phaseDiffPrevious = maxPhaseDiff;
            for (int k = iSource; k < iReceiver; k++) {
                // Note: the c++ implementation considers the convex segments for the determination
                // of the transition frequency (which slightly degrades the unit test results)
                if (groundProfile.isConvexSegment(k, iSource, iReceiver)){
                    continue;
                }
                dimension = fresnelEllipse(k, iSource, iReceiver, i);
                double xi1 = (groundProfile.getLocalAbscissa(k, k, iSource) - dimension.center) / dimension.semiMajorAxis;
                double xi2 = (groundProfile.getLocalAbscissa(k+1, k, iSource) - dimension.center) / dimension.semiMajorAxis;
                if (fresnelWeighting(k, iSource, iReceiver,xi1, xi2) == 0){
                    continue;
                }
                phaseDiff = phaseDifference(k, iSource, iReceiver, i, reflectionCoefficient[k-iSource][i]);
                if (phaseDiff > maxPhaseDiff){
                    maxPhaseDiff = phaseDiff;
                }
            }
            if (maxPhaseDiff > Math.PI/2 && fMin == 0) {
                if (i == 0){
                    fMin = frequency.getFirst() / 2;
                } else {
                    fMin = frequency.get(i-1) + (frequency.get(i) - frequency.get(i-1))
                            * (Math.PI/2 - phaseDiffPrevious) / (maxPhaseDiff - phaseDiffPrevious) ;
                }
            }
            if (maxPhaseDiff > Math.PI) {
                if (i == 0){
                    fMax = frequency.getFirst();
                } else {
                    fMax = frequency.get(i-1) + (frequency.get(i) - frequency.get(i-1))
                            * (Math.PI - phaseDiffPrevious) / (maxPhaseDiff - phaseDiffPrevious) ;
                }
                break;
            }
        }
        // If maxPhaseDiff > Math.PI is not reached
        if(fMin == 0){
            fMin = frequency.getLast() ;
        }
        if (fMax == 0) {
            fMax = frequency.get(frequency.size()-2) * 2 ;
        }
        waveNumber = wavenumberInitial;
        return Math.sqrt(fMin * fMax);
    }
}
