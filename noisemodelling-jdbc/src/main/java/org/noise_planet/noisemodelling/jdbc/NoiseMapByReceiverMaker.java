/**
 * NoiseModelling is a library capable of producing noise maps. It can be freely used either for research and education, as well as by experts in a professional use.
 * <p>
 * NoiseModelling is distributed under GPL 3 license. You can read a copy of this License in the file LICENCE provided with this software.
 * <p>
 * Official webpage : http://noise-planet.org/noisemodelling.html
 * Contact: contact@noise-planet.org
 */

package org.noise_planet.noisemodelling.jdbc;

import org.h2gis.api.ProgressVisitor;
import org.h2gis.utilities.*;
import org.h2gis.utilities.dbtypes.DBTypes;
import org.h2gis.utilities.dbtypes.DBUtils;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Envelope;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.PrecisionModel;
import org.locationtech.jts.io.WKTWriter;
import org.noise_planet.noisemodelling.jdbc.input.DefaultTableLoader;
import org.noise_planet.noisemodelling.jdbc.input.SceneDatabaseInputSettings;
import org.noise_planet.noisemodelling.jdbc.input.SceneWithEmission;
import org.noise_planet.noisemodelling.jdbc.output.DefaultCutPlaneProcessing;
import org.noise_planet.noisemodelling.jdbc.utils.CellIndex;
import org.noise_planet.noisemodelling.pathfinder.CutPlaneVisitorFactory;
import org.noise_planet.noisemodelling.pathfinder.PathFinder;
import org.noise_planet.noisemodelling.pathfinder.path.MirrorReceiversCompute;
import org.noise_planet.noisemodelling.pathfinder.path.Scene;
import org.noise_planet.noisemodelling.pathfinder.utils.documents.KMLDocument;
import org.noise_planet.noisemodelling.pathfinder.utils.profiler.ProfilerThread;
import org.noise_planet.noisemodelling.propagation.PropagationModelFactory;
import org.noise_planet.noisemodelling.propagation.cnossos.CnossosPropagationModelFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Compute noise propagation at specified receiver points.
 * @author Nicolas Fortin
 */
public class NoiseMapByReceiverMaker extends GridMapMaker {
    private final String receiverTableName;
    private TableLoader tableLoader = new DefaultTableLoader();
    /** Tell table writer thread to empty current stacks then stop waiting for new data */
    public AtomicBoolean exitWhenDone = new AtomicBoolean(false);
    /** If true, all processing are aborted and all threads will be shutdown */
    public AtomicBoolean aborted = new AtomicBoolean(false);
    private final NoiseMapDatabaseParameters noiseMapDatabaseParameters = new NoiseMapDatabaseParameters();
    private IComputeRaysOutFactory computeRaysOutFactory;
    private final Logger logger = LoggerFactory.getLogger(NoiseMapByReceiverMaker.class);
    private int threadCount = 0;
    private ProfilerThread profilerThread;
    public String exportKmlName = "cell_%d_%d.kml";
    public PropagationModelFactory propagationModel = new CnossosPropagationModelFactory();

    SceneDatabaseInputSettings sceneDatabaseInputSettings = new SceneDatabaseInputSettings();
    /** the maximum number of image receivers to generate per receiver */
    private int mirrorReceiverCapacity = MirrorReceiversCompute.DEFAULT_MIRROR_RECEIVER_CAPACITY;

    /**
     * Constructor for NoiseMapByReceiverMaker object.
     *
     * @param buildingsTableName Buildings table
     * @param sourcesTableName  Source table
     * @param receiverTableName Receiver table
     */
    public NoiseMapByReceiverMaker(String buildingsTableName, String sourcesTableName, String receiverTableName) {
        super(buildingsTableName, sourcesTableName);
        this.receiverTableName = receiverTableName;
        computeRaysOutFactory = new DefaultCutPlaneProcessing(noiseMapDatabaseParameters, exitWhenDone, aborted);
    }

    /**
     * @return Settings of the database (expected tables names; fields, global settings of the computation)
     */
    public NoiseMapDatabaseParameters getNoiseMapDatabaseParameters() {
        return noiseMapDatabaseParameters;
    }


    /**
     * This table must contain a source identifier column named IDSOURCE, a **PERIOD** VARCHAR field,
     * and emission spectrum in dB(A).
     * Spectrum column name must be LW{@link #sound_lvl_field}. Where HERTZ is a number
     * @return Source emission table name*
     */
    public String getSourcesEmissionTableName() {
        return sceneDatabaseInputSettings.getSourcesEmissionTableName();
    }


    public SceneDatabaseInputSettings.INPUT_MODE getInputMode() {
        return sceneDatabaseInputSettings.getInputMode();
    }

    public void setInputMode(SceneDatabaseInputSettings.INPUT_MODE inputMode) {
        sceneDatabaseInputSettings.setInputMode(inputMode);
    }

    public String getSourceEmissionPrimaryKeyField() {
        return sceneDatabaseInputSettings.getSourceEmissionPrimaryKeyField();
    }

    public void setSourceEmissionPrimaryKeyField(String sourceEmissionPrimaryKeyField) {
        sceneDatabaseInputSettings.setSourceEmissionPrimaryKeyField(sourceEmissionPrimaryKeyField);
    }


    public String getFrequencyFieldPrepend() {
        return sceneDatabaseInputSettings.getFrequencyFieldPrepend();
    }

    /**
     * @param frequencyFieldPrepend Text preceding the frequency in source emission table (default LW)
     */
    public void setFrequencyFieldPrepend(String frequencyFieldPrepend) {
        sceneDatabaseInputSettings.setFrequencyFieldPrepend(frequencyFieldPrepend);
    }

    public SceneDatabaseInputSettings getSceneInputSettings() {
        return sceneDatabaseInputSettings;
    }

    /**
     * This table must contain a source identifier column named IDSOURCE, a **PERIOD** VARCHAR field,
     * and emission spectrum in dB(A) or road traffic information
     * Spectrum column name must be LW{@link #sound_lvl_field}. Where HERTZ is a number
     * @param sourcesEmissionTableName Source emission table name
     */
    public void setSourcesEmissionTableName(String sourcesEmissionTableName) {
        sceneDatabaseInputSettings.setSourcesEmissionTableName(sourcesEmissionTableName);
    }

    /**
     * Computation stacks and timing are collected by this class in order
     * to profile the execution of the simulation
     * @return Instance of ProfilerThread or null
     */
    public ProfilerThread getProfilerThread() {
        return profilerThread;
    }

    /**
     * @return Receiver table name
     */
    public String getReceiverTableName() {
        return receiverTableName;
    }

    /**
     * Computation stacks and timing are collected by this class in order
     * to profile the execution of the simulation
     * @param profilerThread Instance of ProfilerThread
     */
    public void setProfilerThread(ProfilerThread profilerThread) {
        this.profilerThread = profilerThread;
    }

    /**
     * @param computeRaysOutFactory Factory to create output data handler for each cell
     */
    public void setComputeRaysOutFactory(IComputeRaysOutFactory computeRaysOutFactory) {
        this.computeRaysOutFactory = computeRaysOutFactory;
    }

    /**
     * @return Factory to create an output data handler for each cell the default is {@link DefaultCutPlaneProcessing}
     */
    public IComputeRaysOutFactory getComputeRaysOutFactory() {
        return computeRaysOutFactory;
    }

    /**
     * Do not call this method after {@link #initialize(Connection)} has been called
     * @param tableLoader Object that generate scene for each sub-cell using database data
     */
    public void setPropagationProcessDataFactory(TableLoader tableLoader) {
        this.tableLoader = tableLoader;
    }

    /**
     * @return Object that generate scene for each sub-cell using database data
     */
    public TableLoader getPropagationProcessDataFactory() {
        return tableLoader;
    }

    /**
     * @return Number of threads used for ray propagation, 0 means automatic detection of number of CPU cores
     */
    public int getThreadCount() {
        return threadCount;
    }

    /**
     * @param threadCount Number of threads used for ray propagation, 0 means automatic detection of number of CPU cores
     */
    public void setThreadCount(int threadCount) {
        this.threadCount = threadCount;
    }

    /**
     * Initialisation of data structures needed for sound propagation.
     * @param connection JDBC Connection
     * @param cellIndex Computation area index
     * @param skipReceivers Do not process the receivers primary keys in this set and once included add the new receivers primary in it
     * @return Data input for cell evaluation
     * @throws SQLException SQL exception instance
     */
    public SceneWithEmission prepareCell(Connection connection, CellIndex cellIndex,
                                         Set<Long> skipReceivers) throws SQLException {

        Envelope cellEnvelope = getCellEnv(cellIndex);

        if(verbose) {
            WKTWriter roundWKTWriter = new WKTWriter();
            roundWKTWriter.setPrecisionModel(new PrecisionModel(1.0));
            logger.info("Begin processing of cell {} Compute domain is:\n {}", getCellIdentifier(cellIndex.getLongitudeIndex(), cellIndex.getLatitudeIndex()),
                    roundWKTWriter.write(geometryFactory.toGeometry(cellEnvelope)));
        }

        return tableLoader.create(connection, cellIndex, skipReceivers);
    }

    /**
     * Retrieves the computation envelope based on data stored in the database tables.
     * @param connection the database connection.
     * @return the computation envelope containing the bounding box of the data stored in the specified tables.
     * @throws SQLException if an SQL exception occurs while retrieving the envelope.
     */
    @Override
    public Envelope getComputationEnvelope(Connection connection) throws SQLException {
        DBTypes dbTypes = DBUtils.getDBType(connection);
        Envelope envelopeInternal = GeometryTableUtilities.getEnvelope(connection, TableLocation.parse(receiverTableName, dbTypes)).getEnvelopeInternal();
        envelopeInternal.expandBy(maximumPropagationDistance);
        return envelopeInternal;
    }
    /**
     * Fetch all receivers and compute cells that contains receivers
     * @param connection JDBC Connection
     * @return Cell index with number of receivers
     * @throws SQLException SQL exception instance
     */
    public Map<CellIndex, Integer> searchPopulatedCells(Connection connection) throws SQLException {
        if (mainEnvelope == null || mainEnvelope.isNull()) {
            throw new IllegalStateException("Call initialize before calling searchPopulatedCells");
        }

        List<String> geometryFields = GeometryTableUtilities.getGeometryColumnNames(connection, TableLocation.parse(receiverTableName));
        if (geometryFields.isEmpty()) {
            throw new SQLException("The table " + receiverTableName + " does not contain a Geometry field, then the extent cannot be computed");
        }

        logger.info("Collect all receivers in order to localize populated cells");
        String geometryField = geometryFields.getFirst();

        Map<CellIndex, Integer> cellIndices = new HashMap<>();

        String query = "SELECT " + geometryField + " FROM " + receiverTableName;
        try (Statement stmt = connection.createStatement()) {
            stmt.setFetchSize(1000);

            try (ResultSet rs = stmt.executeQuery(query);
                 SpatialResultSet srs = rs.unwrap(SpatialResultSet.class)) {

                while (srs.next()) {
                    Geometry pt = srs.getGeometry();
                    if (pt != null && !pt.isEmpty()) {
                        Coordinate ptCoord = pt.getCoordinate();
                        if (ptCoord != null) {
                            CellIndex cellIndex = getCellIndexFromCoordinate(ptCoord);
                            assert cellIndex != null;
                            cellIndices.merge(cellIndex, 1, Integer::sum);
                        }
                    }
                }
            }
        }

        return cellIndices;
    }

    private CellIndex getCellIndexFromCoordinate(Coordinate ptCoord) {
        if (!subDivideCell) {
            return new CellIndex(0, 0);
        }

        // Calculate cell indices using the cell width and height directly
        // Following the same approach as GridMapMaker's grid computation
        
        double cellWidth = getCellWidth();
        double cellHeight = getCellHeight();
        
        // Compute cell indices using the standard grid division
        int i = (int) Math.floor(ptCoord.x / cellWidth);
        int j = (int) Math.floor(ptCoord.y / cellHeight);

        return new CellIndex(i, j);
    }

    /**
     * Launch sound propagation
     * @param connection JDBC Connection
     * @param cellIndex Computation area index
     * @param progression Progression info
     * @param skipReceivers Do not process the receivers primary keys in this set and once included add the new receivers primary in it
     * @return Output data instance for this cell
     * @throws SQLException SQL exception instance
     */
    public CutPlaneVisitorFactory evaluateCell(Connection connection, CellIndex cellIndex,
                                        ProgressVisitor progression, Set<Long> skipReceivers) throws SQLException, IOException {
        SceneWithEmission scene = prepareCell(connection, cellIndex, skipReceivers);

        File sceneExportFolder = getNoiseMapDatabaseParameters().getSceneExportFolder();
        if(sceneExportFolder != null) {
            exportScene(cellIndex, sceneExportFolder, scene);
        }

        if(verbose) {
            logger.info("This computation area contains {} receivers {} sound sources and {} buildings",
                    scene.receivers.size(), scene.sourceGeometries.size(), scene.profileBuilder.getBuildingCount());
        }

        CutPlaneVisitorFactory computeRaysOut = computeRaysOutFactory.create(scene, propagationModel);

        PathFinder computeRays = new PathFinder(scene, progression);

        if(profilerThread != null) {
            computeRays.setProfilerThread(profilerThread);
        }

        if(threadCount > 0) {
            computeRays.setThreadCount(threadCount);
        }

        computeRays.run(computeRaysOut);

        return computeRaysOut;
    }

    /**
     * Export processed scene input data
     * @param cellIndex Index of the current processing cell
     * @param sceneExportFolder Where to store the file
     * @param scene Current cell input data
     * @throws IOException io issues
     */
    public void exportScene(CellIndex cellIndex, File sceneExportFolder, Scene scene) throws IOException {
        // Export the scene as KML
        if(sceneExportFolder.exists()) {
            File kmlFile = new File(sceneExportFolder,
                    String.format(Locale.ROOT, exportKmlName, cellIndex.getLongitudeIndex(),
                            cellIndex.getLatitudeIndex()));
            logger.info("Exporting scene to KML file {}", kmlFile.getAbsolutePath());
            try(FileOutputStream fileOutputStream = new FileOutputStream(kmlFile)) {
                try {
                    KMLDocument.exportProfileBuilderData(fileOutputStream, scene,
                            geometryFactory.getSRID());
                } catch (IOException ex) {
                    logger.warn("Error while creating the KML file {}, skipping it", sceneExportFolder.getAbsolutePath(), ex);
                }
            }
        } else {
            logger.warn("Scene export folder {} does not exists, skip writing files", sceneExportFolder.getAbsolutePath());
        }
    }

    /**
     * @return Class used to load tables for input data
     */
    public TableLoader getTableLoader() {
        return tableLoader;
    }

    /**
     * Initializes the noise map computation process.
     * @param connection Active connection
     * @throws SQLException if an SQL exception occurs during initialization.
     */
    @Override
    public void initialize(Connection connection) throws SQLException {
        super.initialize(connection);
        tableLoader.initialize(connection, this);
        computeRaysOutFactory.initialize(connection, this);
    }

    /**
     * Run NoiseModelling with provided parameters, return when computation is done
     */
    public void run(Connection connection, ProgressVisitor progressLogger) throws SQLException {
        initialize(connection);

        // Set of already processed receivers
        Set<Long> receivers = new HashSet<>();

        // Fetch cell identifiers with receivers
        Map<CellIndex, Integer> cells = searchPopulatedCells(connection);
        ProgressVisitor progressVisitor = progressLogger.subProcess(cells.size());

        try {
            computeRaysOutFactory.start(progressVisitor);
            for (CellIndex cellIndex : new TreeSet<>(cells.keySet())) {
                // Run ray propagation
                try {
                    evaluateCell(connection, cellIndex, progressVisitor, receivers);
                    if(progressLogger.isCanceled()) {
                        // Computation has been canceled, exit the loop
                        break;
                    }
                } catch (IOException ex) {
                    throw new SQLException(ex);
                }
            }
        } finally {
            computeRaysOutFactory.stop();
        }
    }

    /**
     * @return Maximum number of image receivers to generate
     */
    public int getMirrorReceiverCapacity() {
        return mirrorReceiverCapacity;
    }

    /**
     * Sets the maximum number of image receivers to generate per receiver. The default is
     * {@link MirrorReceiversCompute#DEFAULT_MIRROR_RECEIVER_CAPACITY} ({@link Integer#MAX_VALUE}),
     * which effectively imposes no limit. Call this method before starting a noise-map computation
     * to apply a smaller limit, for example {@code setMirrorReceiverCapacity(100)}.
     * @param mirrorReceiverCapacity the maximum number of image receivers to generate per receiver
     */
    public void setMirrorReceiverCapacity(int mirrorReceiverCapacity) {
        this.mirrorReceiverCapacity = mirrorReceiverCapacity;
    }

    /**
     * Setter for the propagation model to be used (this method should be called before setting any attenuation
     * parameter in tableLoader as it resets the defaultParameters)
     * @param propagationModel Propagation model creator
     */
    public void setPropagationModel(PropagationModelFactory propagationModel) {
        this.propagationModel = propagationModel;
        if(this.getPropagationProcessDataFactory() instanceof DefaultTableLoader tableLoader) {
            tableLoader.defaultParameters = propagationModel.createAttenuationParameters();
        }
    }

    /**
     * A factory interface for initializing input propagation process data for noise map computation.
     */
    public interface TableLoader {

        /**
         * Called only once when the settings are set.
         * @param connection             the database connection to be used for initialization.
         * @param noiseMapByReceiverMaker the noise map by receiver maker object associated with the computation process.
         * @throws SQLException if an SQL exception occurs while initializing the propagation process data factory.
         */
        void initialize(Connection connection, NoiseMapByReceiverMaker noiseMapByReceiverMaker) throws SQLException;

        /**
         * Called on each subdomain in order to create cell input data.
         *
         * @param connection          Active connection
         * @param cellIndex           Active cell covering the computation
         * @param skipReceivers Do not process the receivers primary keys in this set and once included add the new receivers primary in it
         * @return Scene to feed the data
         */
        SceneWithEmission create(Connection connection, CellIndex cellIndex, Set<Long> skipReceivers) throws SQLException;
    }
}
