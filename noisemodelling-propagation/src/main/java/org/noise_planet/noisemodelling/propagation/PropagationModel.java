/**
 * NoiseModelling is a library capable of producing noise maps. It can be freely used either for research and education, as well as by experts in a professional use.
 * <p>
 * NoiseModelling is distributed under GPL 3 license. You can read a copy of this License in the file LICENCE provided with this software.
 * <p>
 * Official webpage : https://noise-planet.org/noisemodelling.html
 * Contact: contact@noise-planet.org
 */

package org.noise_planet.noisemodelling.propagation;

import org.noise_planet.noisemodelling.pathfinder.profilebuilder.CutProfile;

import java.util.List;

/**
 * Interface for point to point propagation models.
 * Note : the instances of the different implementations of
 * the interface must be thread-safe.
 * @author Martin Glesser
 */
public interface PropagationModel {


    /**
     * Called each time a new cut profile is detected
     */
    void initialize();

    /**
     * Compute the attenuation for a given cut-profile and a given period
     *
     * @param scene Information about the propagation scene
     * @param cutProfile Geometrical cross-section
     * @param attenuationParameters parameters of the computation for the period considered

     * @param isExportAttenuationMatrix if true, store intermediate values in AttenuationOutput for debugging purpose
     * @return List of AttenuationOutput objects (some propagation models return several AttenuationOutput per cutProfile)
     */
    List<AttenuationOutput> computeAttenuation(SceneWithAttenuation scene, CutProfile cutProfile,
                                      AttenuationParameters attenuationParameters,
                                      boolean isExportAttenuationMatrix);
}
