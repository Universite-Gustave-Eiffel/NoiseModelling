package org.noise_planet.noisemodelling.propagation.template;

import org.noise_planet.noisemodelling.propagation.AttenuationParameters;
import org.noise_planet.noisemodelling.propagation.PropagationModel;
import org.noise_planet.noisemodelling.propagation.PropagationModelFactory;

/**
 * Declares the concrete factory method that returns TemplatePropagationModel objects
 * @author Martin Glesser
 */
public class TemplatePropagationModelFactory implements PropagationModelFactory {
    /**
     * Factory method that returns TemplatePropagationModel objects
     * @return TemplatePropagationModel object
     */
    public PropagationModel createPropagationModel(){
        return new TemplatePropagationModel();
    }

    /**
     * Factory method that returns TemplateAttenuationParameters objects
     * @return TemplateAttenuationParameters object
     */
    public AttenuationParameters createAttenuationParameters(){
        return new TemplateAttenuationParameters();
    }
}
