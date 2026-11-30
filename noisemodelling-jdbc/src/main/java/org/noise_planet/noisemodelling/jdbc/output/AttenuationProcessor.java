/**
 * NoiseModelling is a library capable of producing noise maps. It can be freely used either for research and education, as well as by experts in a professional use.
 * <p>
 * NoiseModelling is distributed under GPL 3 license. You can read a copy of this License in the file LICENCE provided with this software.
 * <p>
 * Official webpage : http://noise-planet.org/noisemodelling.html
 * Contact: contact@noise-planet.org
 */

package org.noise_planet.noisemodelling.jdbc.output;

import org.h2gis.api.ProgressVisitor;
import org.noise_planet.noisemodelling.jdbc.EmissionTableGenerator;
import org.noise_planet.noisemodelling.jdbc.NoiseMapDatabaseParameters;
import org.noise_planet.noisemodelling.jdbc.input.SceneDatabaseInputSettings;
import org.noise_planet.noisemodelling.jdbc.input.SceneWithEmission;
import org.noise_planet.noisemodelling.pathfinder.PathFinderProcessor;
import org.noise_planet.noisemodelling.pathfinder.PathFinder;
import org.noise_planet.noisemodelling.pathfinder.path.MirrorReceiversCompute;
import org.noise_planet.noisemodelling.pathfinder.profilebuilder.CutPointReceiver;
import org.noise_planet.noisemodelling.pathfinder.profilebuilder.CutPointSource;
import org.noise_planet.noisemodelling.pathfinder.profilebuilder.CutProfile;
import org.noise_planet.noisemodelling.propagation.*;
import org.noise_planet.noisemodelling.pathfinder.utils.AcousticIndicatorsFunctions;
import org.noise_planet.noisemodelling.propagation.AttenuationOutput;
import org.noise_planet.noisemodelling.propagation.cnossos.AttenuationCnossos;

import java.util.*;
import java.util.concurrent.ConcurrentLinkedDeque;

import static org.noise_planet.noisemodelling.pathfinder.utils.AcousticIndicatorsFunctions.*;
import static org.noise_planet.noisemodelling.pathfinder.utils.AcousticIndicatorsFunctions.wToDb;


/**
 * Launch the PropagationModel's methods to compute the attenuation
 * and push on appropriate stack for exporting result values in a thread
 * safe way. It processes the receiver one at a time. Managed by a single
 * thread.
 */
public class AttenuationProcessor implements PathFinderProcessor {
    private static final int UNKNOWN_SOURCE_ID = -1;
    AttenuationProcessorManager multiThread;
    // When estimating the maximum noise level contribution from a sound source (without information on the propagation profile)
    // apply this gain in order to take account of reflective surfaces and potential atmospheric favorable conditions
    // Pierre Aumond : rough estimate ranging from 3 dB at 10 m to 8 dB at 800 m, assuming a log10 decay.
    public static final double GAIN_ESTIMATED_FREE_FIELD_PATH_A = 2.627;
    public static final double GAIN_ESTIMATED_FREE_FIELD_PATH_B = 0.373;
    AttenuationProcessorManager multiThread;
    NoiseMapDatabaseParameters dbSettings;
    PropagationModel propagationModel;
    public List<AttenuationOutput> attenuationOutputs = new ArrayList<>();

    /**
     * Collected attenuation/noise level on the current receiver
     */
    Map<Integer, TimePeriodParameters> receiverAttenuationList = new HashMap<>();

    /**
     * MaxError DB Processing variable
     * Current, power at receiver, only used to stop looking for far sources
     */
    Map<String, Double> wjAtReceiver = new HashMap<>();

    /**
     * MaxError DB Processing variable
     * Favourable Free Field cumulated global power at receiver, only used to stop looking for far sources
     * Key unique source point identifier
     * Value maximum expected noise level in w
     */
    Map<String, HashMap<SourcePointKey, Double>> maximumWjExpectedSplAtReceiver = new HashMap<>();

    /**
     * MaxError DB Processing variable
     * Sum of the maximumWjExpectedSplAtReceiver values for each period.
     * Updated when a value is added or removed, so the pruning check does not have
     * to sum the values of all the remaining sources for every propagation path.
     */
    Map<String, Double> maximumWjExpectedSplAtReceiverTotal = new HashMap<>();

    ProgressVisitor progressVisitor;

    /**
     * Constructs a AttenuationProcessor object with a multithreaded parent
     * AttenuationProcessorManager instance.
     * This class is not thread-safe
     *
     * @param multiThreadParent multi thread cell computation manager
     * @param progressVisitor progress information
     */
    public AttenuationProcessor(AttenuationProcessorManager multiThreadParent, ProgressVisitor progressVisitor) {
        this.multiThread = multiThreadParent;
        this.dbSettings = multiThreadParent.noiseMapDatabaseParameters;
        this.progressVisitor = progressVisitor;
        // Create a PropagationModel instance
        propagationModel = multiThread.propagationModelFactory.create();
    }

    /**
     * Manage the call to the path finding methods each time a new couple
     * source/receiver has been found.
     *
     * @param src source point information
     * @param rcv receiver point information
     * @param receiverMirrorIndex reflexion information
     * @param propagationProcess PathFinder instance
     * @return Search strategy for the next steps of the path finding
     */
    public PathSearchStrategy onNewRcvSrc(PathFinder.SourcePointInfo src, PathFinder.ReceiverPointInfo rcv,
                                   MirrorReceiversCompute receiverMirrorIndex, PathFinder propagationProcess){
        return propagationModel.callRcvSrcPropagationMethod(src,rcv, receiverMirrorIndex, propagationProcess, this);

    }

    /**
     * Compute the attenuation for a given geometrical cross-section and period and store the
     * results.
     *
     * @param cutProfile geometrical cross-section
     * @param data attenuation computation parameters
     * @param period period identifier
     * @param emission source emission levels for the period
     * @param sourcePk source identifier
     * @return path search strategy
     */
    private PathSearchStrategy processAndStoreAttenuation(CutProfile cutProfile, AttenuationParameters data,
                                                          String period, double[] emission, long sourcePk) {
        return processAndStoreAttenuation(cutProfile, data, period, emission, sourcePk, new ArrayList<>());
    }

    /**
     * Compute the attenuation for a given geometrical cross-section and period and store the
     * results.
     *
     * @param cutProfile geometrical cross-section
     * @param data attenuation computation parameters
     * @param period period identifier
     * @param emission source emission levels for the period
     * @param sourcePk source identifier
     * @param defaultAttenuation attenuation computed with default parameters
     * @return path search strategy
     */
    private PathSearchStrategy processAndStoreAttenuation(CutProfile cutProfile, AttenuationParameters data,
                                                          String period, double[] emission, long sourcePk,
                                                          List<AttenuationOutput> defaultAttenuation) {
        PathSearchStrategy strategy = PathSearchStrategy.CONTINUE;
        final SceneWithEmission scene = multiThread.sceneWithEmission;
        // Avoid multiple attenuation computation with default attenuation parameters
        List<AttenuationOutput> attenuationList;
        if(!defaultAttenuation.isEmpty()){
            attenuationList = defaultAttenuation;
        } else {
            attenuationList = propagationModel.computeAttenuation(scene, cutProfile, data,
                    multiThread.noiseMapDatabaseParameters.exportAttenuationMatrix);
            defaultAttenuation.addAll(attenuationList);
        }
        // export attenuation output (only the rays/propagation path export is requested)
        if(multiThread.noiseMapDatabaseParameters.exportRaysMethod == NoiseMapDatabaseParameters.ExportRaysMethods
                .TO_RAYS_TABLE) {
            for (AttenuationOutput attenuationOutput : attenuationList) {
                AttenuationOutput output = attenuationOutput.deepCopy();
                output.setTimePeriod(period);
                this.attenuationOutputs.add(output);
            }
        }
        for (AttenuationOutput attenuationOutput : attenuationList) {
            double[] attenuationDb = attenuationOutput.getaGlobal();
            double[] attenuation = dBToW(attenuationDb);
            double[] levels;
            if(emission.length != 0 ) {
                levels = multiplicationArray(attenuation, emission);
                if (dbSettings.isMaximumErrorPruningEnabled()) {
                    double powerSum = sumArray(levels);
                    wjAtReceiver.merge(period, powerSum, Double::sum);
                }
            } else {
                levels = attenuation;
            }
            CutPointSource source = cutProfile.getSource();
            CutPointReceiver receiver = cutProfile.getReceiver();
            ReceiverNoiseLevel receiverNoiseLevel =
                    new ReceiverNoiseLevel(new PathFinder.SourcePointInfo(source),
                            new PathFinder.ReceiverPointInfo(receiver), period,
                            levels);
            processNoiseLevel(receiverNoiseLevel);

            // To reduce the computation time, we evaluate the potential remaining power
            // at the receiver and stop processing further sources if we are already close enough to
            // the expected final level at the receiver (if maximumError is defined in dbSettings)
            if(dbSettings.isMaximumErrorPruningEnabled() && scene.wjSources.containsKey(sourcePk)) {
                boolean keepRunning = false;
                // Update remaining expected max power for each source period.
                // We remove the currently processed source point from the precomputed budget.
                ArrayList<SceneWithEmission.PeriodEmission> emissions = scene.wjSources.get(sourcePk);
                SourcePointKey sourcePointKey = new SourcePointKey(source);
                for (SceneWithEmission.PeriodEmission periodEmission : emissions) {
                    final String periodLabel = periodEmission.period;
                    if (maximumWjExpectedSplAtReceiver.containsKey(periodLabel)) {
                        Double removedPower = maximumWjExpectedSplAtReceiver.get(periodLabel).remove(sourcePointKey);
                        if (removedPower != null) {
                            maximumWjExpectedSplAtReceiverTotal.merge(periodLabel, -removedPower, Double::sum);
                        }
                        if (maximumWjExpectedSplAtReceiver.get(periodLabel).isEmpty()) {
                            maximumWjExpectedSplAtReceiver.remove(periodLabel);
                            maximumWjExpectedSplAtReceiverTotal.remove(periodLabel);
                        }
                    }
                }
                for (Map.Entry<String, Double> entry : wjAtReceiver.entrySet()) {
                    final String entryPeriod = entry.getKey();
                    final double levelAtReceiver = entry.getValue();

                    if (!maximumWjExpectedSplAtReceiver.containsKey(entryPeriod)) {
                        // Nothing to evaluate here, as there is no expected further power for this period.
                        continue;
                    }

                    if(levelAtReceiver == 0) {
                        // This receiver still not see noise level for this period
                        keepRunning = true;
                        break;
                    }

                    // Evaluate the current noise level at receiver compared to the final
                    // expected noise level at the receiver.
                    // The sum can be slightly negative because of rounding, clamp it to zero.
                    double nonProcessedPower = Math.max(0.0,
                            maximumWjExpectedSplAtReceiverTotal.getOrDefault(entryPeriod, 0.0));
                    double maximumExpectedLevelInDb = AcousticIndicatorsFunctions.wToDb(levelAtReceiver + nonProcessedPower);
                    double dBDiff = maximumExpectedLevelInDb - wToDb(levelAtReceiver);
                    if (dBDiff > dbSettings.maximumError) {
                        // For this period we still expect to see some significant sources further away.
                        keepRunning = true;
                        break;
                    }
                }
                if(!keepRunning) {
                    strategy = PathSearchStrategy.PROCESS_SOURCE_BUT_SKIP_RECEIVER;
                    // Add distance from this source to receiver in order to get the statistics of the average ignores sources distance
                    // The distance should increase if maxErrorDb is increased
                    multiThread.resultsCache.statisticsSumDistanceCutSourceCount.addAndGet(1);
                    multiThread.resultsCache.statisticsSumDistanceCutSource.addAndGet((long) receiver.coordinate.distance(source.coordinate));
                }
            }
        }
        return strategy;
    }

    /**
     * Update internal map with new attenuation
     * @param noiseLevel receiver noise level
     */
    private void processNoiseLevel(ReceiverNoiseLevel noiseLevel) {
        int keyToUpdate = UNKNOWN_SOURCE_ID;
        if(!dbSettings.isMergeSources()) {
            keyToUpdate = noiseLevel.source.sourceIndex;
        }
        TimePeriodParameters periodParameters = new TimePeriodParameters(
                dbSettings.isMergeSources() ? new PathFinder.SourcePointInfo() : noiseLevel.source,
                noiseLevel.period, noiseLevel.levels);

        receiverAttenuationList.merge(keyToUpdate, periodParameters,
                TimePeriodParameters::update);
    }

    /**
     * Manage attenuation computation each time a cutProfile is found.
     *
     * @param cutProfile vertical profile
     * @return Search strategy
     */
    @Override
    public PathSearchStrategy onNewCutPlane(CutProfile cutProfile) {
        propagationModel.initialize();
        PathSearchStrategy strategy = PathSearchStrategy.CONTINUE;
        multiThread.resultsCache.cutProfileCount.addAndGet(1);
        final SceneWithEmission scene = multiThread.sceneWithEmission;
        CutPointReceiver receiver = cutProfile.getReceiver();
        double closeReflectionWallDistance = receiver == null ? 0 :
                scene.getCloseReceiverReflectionWallDistance(receiver.receiverPk);
        if(closeReflectionWallDistance > 0
                && cutProfile.hasCloseReflectionBeforeReceiver(closeReflectionWallDistance)) {
            return strategy;
        }
        CutPointSource source = cutProfile.getSource();
        long sourcePk = source.sourcePk == -1 ? source.id : source.sourcePk;
        if(scene.wjSources.isEmpty()) {
            // No emission push only attenuation for each period
            if(!scene.cnossosParametersPerPeriod.isEmpty()) {
                for (Map.Entry<String, AttenuationParameters> propagationParametersEntry :
                        scene.cnossosParametersPerPeriod.entrySet()) {
                    strategy = processAndStoreAttenuation(cutProfile, propagationParametersEntry.getValue(),
                            propagationParametersEntry.getKey(), new double[0], sourcePk);
                }
            } else {
                strategy = processAndStoreAttenuation(cutProfile, scene.defaultCnossosParameters,
                        "", new double[0], sourcePk);
            }
        } else {
            // Apply period attenuation to emission for each time period covered by the source emission
            if(scene.wjSources.containsKey(sourcePk)) {
                ArrayList<SceneWithEmission.PeriodEmission> emissions = scene.wjSources.get(sourcePk);
                List<AttenuationOutput>  defaultAttenuation = new ArrayList<>();
                for (SceneWithEmission.PeriodEmission periodEmission : emissions) {
                    String period = periodEmission.period;
                    // look for specific atmospheric settings for this period
                    if(scene.cnossosParametersPerPeriod.containsKey(period)) {
                        strategy = processAndStoreAttenuation(cutProfile,
                                scene.cnossosParametersPerPeriod.get(period), period,
                                periodEmission.emission, sourcePk);
                    } else {
                        strategy = processAndStoreAttenuation(cutProfile, scene.defaultCnossosParameters,
                                period, periodEmission.emission, sourcePk, defaultAttenuation);
                    }
                }
            }
        }
        return strategy;
    }

    /**
     * Compute the minimum attenuation that could exist between two points (so free field with reflective field)
     * @param source Source position x,y,z
     * @param receiver Receiver position x,y,z
     * @param data Scene parameters
     * @return Sound attenuation spectrum in w
     */
    public static double[] minimalDirectFieldAttenuation(PathFinder.SourcePointInfo source, PathFinder.ReceiverPointInfo receiver, AttenuationParameters data) {
        double[] attenuationDb = new double[data.getFrequencies().size()];
        double distance = source.position.distance3D(receiver.position);
        double[] aAtm = AttenuationCnossos.aAtm(data.getAlpha_atmo(), distance);
        double aDiv = AttenuationCnossos.getADiv(distance);
        double gain = getdBGainFreeFied(distance);
        for (int i = 0; i < attenuationDb.length; i++) {
            // add default gain for potential reflective ground/walls
            // add gain due to subdivision of line/Area source to points
            attenuationDb[i] = dBToW(Math.min(0, -(aAtm[i] + aDiv - gain))) * Math.max(source.li, 1.0);
        }
        return attenuationDb;
    }

    /**
     * Compute estimated gain to apply to a FreeField attenuation corresponding to favorable conditions
     * Return between 3 and 10 dB, estimated by @pierromond
     * @param distance Distance in meters
     * @return Gain to apply to the direct field computation with the most favorable conditions of the noise propagation
     */
    private static double getdBGainFreeFied(double distance) {
        return Math.clamp(GAIN_ESTIMATED_FREE_FIELD_PATH_A * Math.log10(distance) + GAIN_ESTIMATED_FREE_FIELD_PATH_B, 3, 10);
    }

    @Override
    public void startReceiver(PathFinder.ReceiverPointInfo receiver, Collection<PathFinder.SourcePointInfo> sourceList) {
        // Create a PropagationModel instance
        propagationModel = multiThread.propagationModelFactory.create();
        // Quickly evaluate the maximum expected power level at receiver location
        // using all nearby sources maximum emission in reflective direct field
        if(dbSettings.isMaximumErrorPruningEnabled() && !multiThread.sceneWithEmission.wjSources.isEmpty()) {
            wjAtReceiver = new HashMap<>(multiThread.sceneWithEmission.periodSet.size());
            for (String period : multiThread.sceneWithEmission.periodSet) {
                wjAtReceiver.put(period, 0.0);
            }
            maximumWjExpectedSplAtReceiver.clear();
            maximumWjExpectedSplAtReceiverTotal.clear();
            multiThread.resultsCache.statisticsSumSourcesCount.addAndGet(sourceList.size());

            final SceneWithEmission scene = multiThread.sceneWithEmission;
            for (PathFinder.SourcePointInfo sourcePointInfo : sourceList) {
                if(scene.wjSources.containsKey(sourcePointInfo.sourcePk)) {
                    ArrayList<SceneWithEmission.PeriodEmission> emissions = scene.wjSources.get(sourcePointInfo.sourcePk);
                    // Cache attenuation by propagation parameters as several periods may use the same settings.
                    Map<AttenuationParameters, double[]> attenuationByParameters = new IdentityHashMap<>();
                    for (SceneWithEmission.PeriodEmission periodEmission : emissions) {
                        // Use period-specific attenuation settings when available so the remaining-power
                        // budget matches the actual period being evaluated by the maxError algorithm.
                        AttenuationParameters parameters = scene.cnossosParametersPerPeriod.getOrDefault(
                                periodEmission.period, scene.defaultCnossosParameters);
                        double[] attenuationPerPeriod = attenuationByParameters.get(parameters);
                        if(attenuationPerPeriod == null) {
                            attenuationPerPeriod = minimalDirectFieldAttenuation(sourcePointInfo, receiver, parameters);
                            attenuationByParameters.put(parameters, attenuationPerPeriod);
                        }
                        double[] wjAtReceiver = multiplicationArray(attenuationPerPeriod, periodEmission.emission);
                        double sumPower = sumArray(wjAtReceiver);
                        HashMap<SourcePointKey, Double> sourceLevel;
                        if(!maximumWjExpectedSplAtReceiver.containsKey(periodEmission.period)) {
                            sourceLevel = new HashMap<>();
                            maximumWjExpectedSplAtReceiver.put(periodEmission.period, sourceLevel);
                        } else {
                            sourceLevel = maximumWjExpectedSplAtReceiver.get(periodEmission.period);
                        }
                        sourceLevel.merge(new SourcePointKey(sourcePointInfo), sumPower, Double::sum);
                        maximumWjExpectedSplAtReceiverTotal.merge(periodEmission.period, sumPower, Double::sum);
                    }
                }
            }
        }
    }

    /**
     * Pushes attenuation data into a concurrent linked deque.
     * @param stack Stack to feed
     * @param data receiver noise level in dB
     */
    public void pushInStack(ConcurrentLinkedDeque<ReceiverNoiseLevel> stack, ReceiverNoiseLevel data) {
        while(multiThread.resultsCache.queueSize.get() > dbSettings.outputMaximumQueue) {
            try {
                Thread.sleep(10);
            } catch (InterruptedException ex) {
                multiThread.aborted.set(true);
                break;
            }
            if(multiThread.aborted.get()) {
                progressVisitor.cancel();
                return;
            }
        }
        stack.add(data);
        multiThread.resultsCache.queueSize.incrementAndGet();
    }

    /**
     * Adds Cnossos paths to a concurrent stack while maintaining the maximum stack size.
     * @param stack Stack to feed
     * @param data rays
     */
    public void pushInStack(ConcurrentLinkedDeque<AttenuationOutput> stack, List<AttenuationOutput> data) {
        while(multiThread.resultsCache.queueSize.get() > dbSettings.outputMaximumQueue) {
            try {
                Thread.sleep(10);
            } catch (InterruptedException ex) {
                multiThread.aborted.set(true);
                break;
            }
            if(multiThread.aborted.get()) {
                progressVisitor.cancel();
                return;
            }
        }
        if(dbSettings.getMaximumRaysOutputCount() == 0 || multiThread.resultsCache.totalRaysInserted.get() < dbSettings.getMaximumRaysOutputCount()) {
            long newTotalRays = multiThread.resultsCache.totalRaysInserted.addAndGet(data.size());
            if(dbSettings.getMaximumRaysOutputCount() > 0 && newTotalRays > dbSettings.getMaximumRaysOutputCount()) {
                // too many rays, remove unwanted rays
                int newListSize = data.size() - (int)(newTotalRays - dbSettings.getMaximumRaysOutputCount());
                if(newListSize > 0) {
                    data = new ArrayList<>(data.subList(0, newListSize));
                } else {
                    data = Collections.emptyList();
                }
            }
            stack.addAll(data);
            multiThread.resultsCache.queueSize.addAndGet(data.size());
        }
    }

    private static double[] getSpectrum(List<double[]> spectrum, int index) {
        if(index >= 0 && index < spectrum.size()) {
            return spectrum.get(index);
        } else {
            return new double[0];
        }
    }

    /**
     * No more propagation paths will be pushed for this receiver identifier
     *
     * @param receiver attributes of the receiver point
     */
    @Override
    public void finalizeReceiver(PathFinder.ReceiverPointInfo receiver) {
        // Push propagation rays (only in case of Cnossos propagation model)
        if(!this.attenuationOutputs.isEmpty()) {
            if(dbSettings.getExportRaysMethod() == NoiseMapDatabaseParameters.ExportRaysMethods.TO_RAYS_TABLE) {
                pushInStack(multiThread.resultsCache.attenuationOutputs, this.attenuationOutputs);
            }
        }
        // Convert to dB then pushed cached entries for this receiver into multi-thread instance
        boolean computeLden = isComputeLden();
        Set<String> collectedPeriod = new HashSet<>();
        for (Map.Entry<Integer, TimePeriodParameters> periodParametersEntry : receiverAttenuationList.entrySet()) {
            TimePeriodParameters periodParameters = periodParametersEntry.getValue();
            for (Map.Entry<String, double[]> levelsAtPeriod : periodParameters.levelsPerPeriod.entrySet()) {
                pushInStack(multiThread.resultsCache.receiverLevels, new ReceiverNoiseLevel(periodParameters.source,
                        receiver, levelsAtPeriod.getKey(),
                        AcousticIndicatorsFunctions.wToDb(levelsAtPeriod.getValue())));
                if(dbSettings.isMergeSources()) {
                    collectedPeriod.add(levelsAtPeriod.getKey());
                }
            }
            if(computeLden) {
                double[] lden = new double[0];
                for (EmissionTableGenerator.STANDARD_PERIOD period : EmissionTableGenerator.STANDARD_PERIOD.values()) {
                    double[] levels = periodParameters.levelsPerPeriod.getOrDefault(
                            EmissionTableGenerator.STANDARD_PERIOD_VALUE[period.ordinal()], new double[0]);
                    // Apply period gain
                    lden = AcousticIndicatorsFunctions.sumArray(lden,
                            AcousticIndicatorsFunctions.multiplicationArray(levels,
                                    EmissionTableGenerator.RATIOS[period.ordinal()]));
                }
                pushInStack(multiThread.resultsCache.receiverLevels, new ReceiverNoiseLevel(periodParameters.source,
                        receiver, EmissionTableGenerator.DEN_PERIOD,
                        AcousticIndicatorsFunctions.wToDb(lden)));
                if(dbSettings.isMergeSources()) {
                    collectedPeriod.add(EmissionTableGenerator.DEN_PERIOD);
                }
            }
        }
        if (dbSettings.isMergeSources()) {
            // If Merge source is activated, the following code will push empty values (-99dB) when no rays have reached the receiver
            Set<String> difference = new HashSet<>(multiThread.sceneWithEmission.periodSet);
            if(computeLden) {
                difference.add(EmissionTableGenerator.DEN_PERIOD);
            }
            difference.removeAll(collectedPeriod);
            // add missing periods levels for this receiver
            double[] levels = new double[multiThread.sceneWithEmission.profileBuilder.frequencyArray.size()];
            Arrays.fill(levels, dbSettings.noSourceNoiseLevel);
            for (String period : difference) {
                pushInStack(multiThread.resultsCache.receiverLevels,
                        new ReceiverNoiseLevel(new PathFinder.SourcePointInfo(), receiver, period, levels));
            }
        }
        if(dbSettings.isMaximumErrorPruningEnabled()) {
            long uniqueSourcePkCount = maximumWjExpectedSplAtReceiver.values().stream()
                    .flatMap(map -> map.keySet().stream())
                    .map(key -> key.sourcePk)
                    .distinct()
                    .count();
            multiThread.resultsCache.statisticsSumSourcesCountIgnored.addAndGet(uniqueSourcePkCount);
        }
        receiverAttenuationList.clear();
        maximumWjExpectedSplAtReceiver.clear();
        maximumWjExpectedSplAtReceiverTotal.clear();
        wjAtReceiver.clear();
        this.attenuationOutputs.clear();
    }

    private boolean isComputeLden() {
        SceneDatabaseInputSettings.INPUT_MODE inputMode =
                multiThread.sceneWithEmission.sceneDatabaseInputSettings.getInputMode();

        // Some input use convention source Day Evening and Night, and the expected result must also include
        // DEN which is a special mix of the three periods
        return inputMode.equals(SceneDatabaseInputSettings.INPUT_MODE.INPUT_MODE_TRAFFIC_FLOW_DEN) ||
                inputMode.equals(SceneDatabaseInputSettings.INPUT_MODE.INPUT_MODE_LW_DEN);
    }


    /**
     * representing the noise levels for different time periods.
     */
    public static class TimePeriodParameters {
        public PathFinder.SourcePointInfo source = null;
        /**
         * Map of attenuation (attenuation not in dB but w)
         */
        public Map<String, double[]> levelsPerPeriod = new HashMap<>();

        public TimePeriodParameters(PathFinder.SourcePointInfo source) {
            this.source = source;
        }

        public TimePeriodParameters(PathFinder.SourcePointInfo source, String period, double[] attenuation) {
            this.source = source;
            levelsPerPeriod.put(period, attenuation);
        }

        public TimePeriodParameters() {
        }

        /**
         * merge attenuation/noise level in w
         * @param other noise level as a function of the period
         * @return noise level as a function of the period
         */
        public TimePeriodParameters update(TimePeriodParameters other) {
            for (Map.Entry<String, double[]> entry : other.levelsPerPeriod.entrySet()) {
                levelsPerPeriod.merge(entry.getKey(), entry.getValue(),
                        AcousticIndicatorsFunctions::sumArray);
            }
            return this;
        }
    }

}
