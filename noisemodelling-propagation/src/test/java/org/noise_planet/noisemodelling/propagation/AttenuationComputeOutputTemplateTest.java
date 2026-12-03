package org.noise_planet.noisemodelling.propagation;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.noise_planet.noisemodelling.pathfinder.PathFinder;
import org.noise_planet.noisemodelling.pathfinder.profilebuilder.CutProfile;
import org.noise_planet.noisemodelling.pathfinder.profilebuilder.ProfileBuilder;
import org.noise_planet.noisemodelling.propagation.template.TemplatePropagationModel;
import org.noise_planet.noisemodelling.propagation.template.TemplatePropagationModelCreator;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class AttenuationComputeOutputTemplateTest {
    private static final double HUMIDITY = 70;
    private static final double TEMPERATURE = 10;

    /**
     * Load a cutProfile from .json file
     *
     * @return cutProfile object
     * @throws IOException if path is incorrect
     */
    private static CutProfile loadCutProfile() throws IOException {
        //Get test data
        URL url = AttenuationComputeOutputTemplateTest.class.getResource("template/case_1_4.json");
        //Out and computation settings
        CutProfile cutProfile;
        Assertions.assertNotNull(url);
        try(InputStream inputStream = url.openStream()) {
            ObjectMapper mapper = new ObjectMapper();
            cutProfile = mapper.readValue(inputStream, CutProfile.class);
        }
        return cutProfile;
    }

    /**
     * Example of test for a propagation model using a cutProfile in .json format
     * as input
     */
    @Test
    public void testPropagationModelFromCutProfile() throws IOException {
        //Get the cutProfile
        CutProfile cutProfile = loadCutProfile();

        //Propagation data building
        ProfileBuilder profileBuilder = new ProfileBuilder()
                .finishFeeding();
        SceneWithAttenuation sceneWithAttenuation = new SceneWithAttenuation(profileBuilder);
        sceneWithAttenuation.sourceGs.put(-1L, 0.5);
        sceneWithAttenuation.defaultCnossosParameters.setHumidity(HUMIDITY);
        sceneWithAttenuation.defaultCnossosParameters.setTemperature(TEMPERATURE);
        //Define propagation model and compute attenuation
        PropagationModel propagationModel = new TemplatePropagationModel();
        List<AttenuationOutput> outputs = propagationModel.computeAttenuation(sceneWithAttenuation, cutProfile,
                sceneWithAttenuation.defaultCnossosParameters, false);
        double[] attenuation = outputs.getFirst().getaGlobal();

        //Assertion
        assertEquals(1, outputs.size());
        assertEquals(0, attenuation[0]);
    }

    private static SceneWithAttenuation buildScene(){
        GeometryFactory geometryFactory = new GeometryFactory();
        ProfileBuilder profileBuilder = new ProfileBuilder();
        profileBuilder
                .addWall(new Coordinate[]{
                        new Coordinate(-100, 40, 10),
                        new Coordinate(100, 40, 10)
                }, -1)
                .finishFeeding();
        SceneWithAttenuation scene = new SceneWithAttenuation(profileBuilder);
        scene.addSource(geometryFactory.createPoint(new Coordinate(30, -10, 2)));
        scene.addReceiver(new Coordinate(30, 20, 2));
        scene.defaultGroundAttenuation = 0.0;
        scene.reflexionOrder = 1;

        AttenuationParameters attData = new AttenuationParameters();
        attData.setHumidity(HUMIDITY);
        attData.setTemperature(TEMPERATURE);
        scene.defaultCnossosParameters = attData;
        return scene;
    }

    /**
     * Example of test for a propagation model using a scene as input
     */
    @Test
    public void testPropagationModelFromScene() {
        SceneWithAttenuation scene = buildScene();
        AttenuationComputeOutput attenuationManager = new AttenuationComputeOutput(true,
                true, scene);
        attenuationManager.setPropagationModelCreator(new TemplatePropagationModelCreator());
        PathFinder pathFinder = new PathFinder(scene);
        pathFinder.setThreadCount(1);
        pathFinder.run(attenuationManager);
        //Assertion
        assertEquals(2, attenuationManager.attenuationOutputs.size());
    }
}
