package org.noise_planet.noisemodelling.propagation.template;

import org.noise_planet.noisemodelling.propagation.PropagationModel;
import org.noise_planet.noisemodelling.propagation.PropagationModelCreator;

/**
 * Declares the concrete factory method that returns TemplatePropagationModel objects
 * @author Martin Glesser
 */
public class TemplatePropagationModelCreator implements PropagationModelCreator {
    /**
     * Factory method that returns TemplatePropagationModel objects
     * @return PropagationModel object
     */
    public PropagationModel create(){
        return new TemplatePropagationModel();
    }
}
