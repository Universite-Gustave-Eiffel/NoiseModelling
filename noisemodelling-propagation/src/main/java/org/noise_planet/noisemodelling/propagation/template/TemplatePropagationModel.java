/**
 * NoiseModelling is a library capable of producing noise maps. It can be freely used either for research and education, as well as by experts in a professional use.
 * <p>
 * NoiseModelling is distributed under GPL 3 license. You can read a copy of this License in the file LICENCE provided with this software.
 * <p>
 * Official webpage : https://noise-planet.org/noisemodelling.html
 * Contact: contact@noise-planet.org
 */

package org.noise_planet.noisemodelling.propagation.template;

import org.noise_planet.noisemodelling.pathfinder.profilebuilder.CutProfile;
import org.noise_planet.noisemodelling.propagation.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Template of propagation model. To be used as a basis
 * for new propagation model implementation.
 * @author Martin Glesser
 */
public class TemplatePropagationModel implements PropagationModel {

    /**
     * Constructor for TemplatePropagationModel objects
     */
    public TemplatePropagationModel(){}

    /**
     * Initialize the attenuation computation each time a new cut plane is detected
     */
    @Override
    public void initialize() {

    }

    /**
     * Compute the attenuation for a given cut-profile
     *
     * @param scene Geometrical information about the propagation scene
     * @param cutProfile Geometrical cross-section
     * @param attenuationParameters parameters of the computation
     * @param isExportAttenuationMatrix if true, store intermediate values in attenuationOutput for debugging purpose
     * @return List of AttenuationOutput objects
     */
    public List<AttenuationOutput> computeAttenuation(SceneWithAttenuation scene, CutProfile cutProfile,
                                                      AttenuationParameters attenuationParameters,
                                                      boolean isExportAttenuationMatrix) {
        // Attenuation computation here
        List<AttenuationOutput> attenuationOutputs = new ArrayList<>();
        AttenuationOutput attenuationOutput = new AttenuationOutput(cutProfile); // Store propagation path
        attenuationOutput.setMeteoType(MeteoType.CUSTOM); // Store meteo type
        double[] attenuation = new double[scene.defaultCnossosParameters.getFrequencies().size()];
        Arrays.fill(attenuation, 0);
        attenuationOutput.aGlobal = attenuation;
        attenuationOutput.lineString = cutProfile.getPropagationPath();
        attenuationOutputs.add(attenuationOutput);
        //
        return attenuationOutputs;
    }

}
