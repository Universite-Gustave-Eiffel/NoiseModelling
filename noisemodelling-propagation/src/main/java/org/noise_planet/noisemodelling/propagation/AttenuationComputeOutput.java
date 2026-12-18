/**
 * NoiseModelling is a library capable of producing noise maps. It can be freely used either for research and education, as well as by experts in a professional use.
 * <p>
 * NoiseModelling is distributed under GPL 3 license. You can read a copy of this License in the file LICENCE provided with this software.
 * <p>
 * Official webpage : http://noise-planet.org/noisemodelling.html
 * Contact: contact@noise-planet.org
 */

package org.noise_planet.noisemodelling.propagation;


import org.h2gis.api.ProgressVisitor;
import org.noise_planet.noisemodelling.pathfinder.*;
import org.noise_planet.noisemodelling.pathfinder.path.Scene;
import org.noise_planet.noisemodelling.propagation.cnossos.CnossosPropagationModelFactory;


import java.util.*;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Way to store data computed by threads.
 * Multiple threads use one instance.
 * This class must be thread safe
 * @author Nicolas Fortin
 * @author Pierre Aumond
 */
public class AttenuationComputeOutput implements CutPlaneVisitorFactory {
    public ConcurrentLinkedDeque<ReceiverNoiseLevel> receiversAttenuationLevels = new ConcurrentLinkedDeque<>();
    public Deque<AttenuationOutput> attenuationOutputs = new ConcurrentLinkedDeque<>();
    public boolean exportPaths;
    public boolean exportAttenuationMatrix;
    public AtomicInteger cutProfileCount = new AtomicInteger();
    public AtomicLong nb_couple_receiver_src = new AtomicLong();
    public AtomicLong nb_obstr_test = new AtomicLong();
    public AtomicLong nb_image_receiver = new AtomicLong();
    public AtomicLong nb_reflexion_path = new AtomicLong();
    public AtomicLong nb_diffraction_path = new AtomicLong();
    public AtomicInteger cellComputed = new AtomicInteger();
    public SceneWithAttenuation scene;
    public PropagationModelFactory propagationModelFactory;

    /**
     * Constructor for AttenuationComputeOutput objects. The CNOSSOS propagation model is used by default.
     * This choice can be overridden by setting another propagationModelFactory.
     * @param exportPaths if true, the propagation paths are exported
     * @param exportAttenuationMatrix if true, the intermediate  outputs are exported
     * @param scene propagation scene
     */
    public AttenuationComputeOutput(boolean exportPaths, boolean exportAttenuationMatrix, SceneWithAttenuation scene) {
        this.exportPaths = exportPaths;
        this.exportAttenuationMatrix = exportAttenuationMatrix;
        this.propagationModelFactory = new CnossosPropagationModelFactory();
        this.scene = scene;
    }

    public Scene getScene() {
        return scene;
    }

    /**
     *
     * @return an instance of the interface IComputePathsOut
     */
    @Override
    public CutPlaneVisitor subProcess(ProgressVisitor progressVisitor) {
        return new AttenuationVisitor(this);
    }

    /**
     *
     * @return a list of SourceReceiverAttenuation
     */
    public List<ReceiverNoiseLevel> getVerticesSoundLevel() {
        return new ArrayList<>(receiversAttenuationLevels);
    }

    /**
     *
     * @return a list of AttenuationOutputs
     */
    public List<AttenuationOutput> getAttenuationOutputs() {
        return new ArrayList<>(attenuationOutputs);
    }

    public void clearAttenuationOutputs() {
        attenuationOutputs.clear();
    }

    public void appendReflexionPath(long added) {
        nb_reflexion_path.addAndGet(added);
    }

    public void appendDiffractionPath(long added) {
        nb_diffraction_path.addAndGet(added);
    }

    public void appendImageReceiver(long added) {
        nb_image_receiver.addAndGet(added);
    }

    public void appendSourceCount(long srcCount) {
        nb_couple_receiver_src.addAndGet(srcCount);
    }

    public void appendFreeFieldTestCount(long freeFieldTestCount) {
        nb_obstr_test.addAndGet(freeFieldTestCount);
    }

    public synchronized void log(String str) {

    }

    /**
     * Increment cell computed counter by 1
     */
    public synchronized void appendCellComputed() {
        cellComputed.addAndGet(1);
    }

    public synchronized long getCellComputed() {
        return cellComputed.get();
    }

    public void setPropagationModelCreator(PropagationModelFactory propagationModelFactory) {
        this.propagationModelFactory = propagationModelFactory;
    }
}
