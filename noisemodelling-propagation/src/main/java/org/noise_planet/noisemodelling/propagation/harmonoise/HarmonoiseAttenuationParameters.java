package org.noise_planet.noisemodelling.propagation.harmonoise;

import org.noise_planet.noisemodelling.propagation.AttenuationParameters;
import org.noise_planet.noisemodelling.propagation.cnossos.CnossosAttenuationParameters;

/**
 * Input parameters for the Harmonoise P2P propagation model
 * @author Martin Glesser
 */
public class HarmonoiseAttenuationParameters extends AttenuationParameters {
    private double aMeteo = 0; // linear component of the lin/log celerity profile
    private double bMeteo = 0; // log component of the lin/log celerity profile
    private double segmentLengthRatio = 1; // set ratio > 1 to split the ground profile in smaller segments before curvature
    private double stdHs = 0; // standard deviation on the source height
    private double stdHr = 0; // standard deviation on the receiver height
    private double gammaT = 5 * Math.pow(10,-6); // typical value for moderate turbulence
    private boolean isFrequencyAveragingOnly = true;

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
        this.segmentLengthRatio = other.segmentLengthRatio;
        this.stdHr = other.stdHr;
        this.stdHs = other.stdHs;
        this.gammaT = other.gammaT;
        this.isFrequencyAveragingOnly = other.isFrequencyAveragingOnly;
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

    public double getSegmentLengthRatio() {
        return segmentLengthRatio;
    }

    public void setSegmentLengthRatio(double segmentLengthRatio) {
        this.segmentLengthRatio = segmentLengthRatio;
    }

    public double getStdHs() {
        return stdHs;
    }

    public double getStdHr() {
        return stdHr;
    }

    public double getGammaT() {
        return gammaT;
    }

    public boolean isFrequencyAveragingOnly() {
        return isFrequencyAveragingOnly;
    }

    public void setStdHs(double stdHs) {
        this.stdHs = stdHs;
    }

    public void setStdHr(double stdHr) {
        this.stdHr = stdHr;
    }
}
