package org.noise_planet.noisemodelling.propagation.harmonoise;

import org.noise_planet.noisemodelling.propagation.AttenuationParameters;
import org.noise_planet.noisemodelling.propagation.cnossos.CnossosAttenuationParameters;

/**
 * Input parameters for the Harmonoise P2P propagation model
 * @author Pierre Aumond
 * @author Judicaël Picaut, UMRAE
 */
public class HarmonoiseAttenuationParameters extends AttenuationParameters {
    double aMeteo = 0; // linear component of the lin/log celerity profile
    double bMeteo = 0; // log component of the lin/log celerity profile
    double z0 = 0;
    double segmentLengthRatio = 1; // set ratio > 1 to split the ground profile in smaller segments before curvature

    public HarmonoiseAttenuationParameters() {
        this(false);
    }

    public HarmonoiseAttenuationParameters(boolean thirdOctave) {
        super(thirdOctave);
    }

    /**
     * Copy constructor
     */
    public HarmonoiseAttenuationParameters(HarmonoiseAttenuationParameters other) {
        super(other);
        this.aMeteo = other.aMeteo;
        this.bMeteo = other.bMeteo;
        this.z0 = other.z0;
        this.segmentLengthRatio = other.segmentLengthRatio;
    }

    public double getaMeteo() {
        return aMeteo;
    }

    public void setaMeteo(double aMeteo) {
        this.aMeteo = aMeteo;
    }

    public double getbMeteo() {
        return bMeteo;
    }

    public void setbMeteo(double bMeteo) {
        this.bMeteo = bMeteo;
    }

    public double getZ0() {
        return z0;
    }

    public void setZ0(double z0) {
        this.z0 = z0;
    }

    public double getSegmentLengthRatio() {
        return segmentLengthRatio;
    }

    public void setSegmentLengthRatio(double segmentLengthRatio) {
        this.segmentLengthRatio = segmentLengthRatio;
    }
}
