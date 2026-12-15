/**
 * NoiseModelling is a library capable of producing noise maps. It can be freely used either for research and education, as well as by experts in a professional use.
 * <p>
 * NoiseModelling is distributed under GPL 3 license. You can read a copy of this License in the file LICENCE provided with this software.
 * <p>
 * Official webpage : http://noise-planet.org/noisemodelling.html
 * Contact: contact@noise-planet.org
 */

package org.noise_planet.noisemodelling.propagation.cnossos;

import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.noise_planet.noisemodelling.pathfinder.PathFinder;
import org.noise_planet.noisemodelling.pathfinder.profilebuilder.CutProfile;
import org.noise_planet.noisemodelling.pathfinder.profilebuilder.ProfileBuilder;
import org.noise_planet.noisemodelling.propagation.AttenuationComputeOutput;
import org.noise_planet.noisemodelling.propagation.AttenuationOutput;
import org.noise_planet.noisemodelling.propagation.AttenuationParameters;
import org.noise_planet.noisemodelling.propagation.SceneWithAttenuation;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Favourable reflection on a low building behind the receiver. The source is 200 m from the receiver and the
 * reflecting facade 50 m behind the receiver, so the unfolded path is 300 m long. In favourable conditions the
 * reflection point is constructed with curved lines (Directive 2002/49/EC, Annex II): the curved ray passes
 * about 3.9 m above the ground at the facade. A facade of 3 m cannot reflect it; a facade of 6 m can.
 */
class CurvedReflectionPathTest {

    private static AttenuationComputeOutput run(double buildingHeight, boolean exportAttenuationMatrix) {
        ProfileBuilder profileBuilder = new ProfileBuilder();
        profileBuilder.addBuilding(new Coordinate[]{
                new Coordinate(250, -50, buildingHeight),
                new Coordinate(260, -50, buildingHeight),
                new Coordinate(260, 50, buildingHeight),
                new Coordinate(250, 50, buildingHeight)
        });
        profileBuilder.finishFeeding();

        SceneWithAttenuation scene = new SceneWithAttenuation(profileBuilder);
        scene.addSource(new GeometryFactory().createPoint(new Coordinate(0, 0, 0.05)));
        scene.addReceiver(new Coordinate(200, 0, 1.5));
        scene.defaultGroundAttenuation = 0.0;
        scene.reflexionOrder = 1;
        scene.setComputeHorizontalDiffraction(false);
        scene.defaultCnossosParameters = new AttenuationParameters();

        AttenuationComputeOutput propDataOut = new AttenuationComputeOutput(true, exportAttenuationMatrix, scene);
        PathFinder computeRays = new PathFinder(scene);
        computeRays.setThreadCount(1);
        computeRays.run(propDataOut);
        return propDataOut;
    }

    private static List<CnossosAttenuationOutput> reflectionPaths(AttenuationComputeOutput propDataOut, boolean favourable) {
        List<CnossosAttenuationOutput> paths = new ArrayList<>();
        for (AttenuationOutput output : propDataOut.getAttenuationOutputs()) {
            CnossosAttenuationOutput cnossosOutput = (CnossosAttenuationOutput) output;
            if (cnossosOutput.getCutProfile().getProfileType() == CutProfile.PROFILE_TYPE.REFLECTION
                    && cnossosOutput.propagationPath.isFavourable() == favourable) {
                paths.add(cnossosOutput);
            }
        }
        return paths;
    }

    private static int countReflectionPaths(double buildingHeight, boolean favourable) {
        return reflectionPaths(run(buildingHeight, false), favourable).size();
    }

    @Test
    void favourableRayPassesOverLowFacadeBehindReceiver() {
        assertEquals(1, countReflectionPaths(3.0, false));
        assertEquals(0, countReflectionPaths(3.0, true));
    }

    @Test
    void favourableRayReflectsOnHighFacadeBehindReceiver() {
        assertEquals(1, countReflectionPaths(6.0, false));
        assertEquals(1, countReflectionPaths(6.0, true));
    }

    /**
     * A favourable reflection that is still kept must remain a physically valid attenuation. This keeps the bounds
     * check that the RegressionTestReflection profiles used to run on their second (favourable) path: this fix
     * legitimately drops those spurious reflections, so the check is exercised here on the 6 m facade of
     * {@link #favourableRayReflectsOnHighFacadeBehindReceiver}, which is kept.
     */
    @Test
    void keptFavourableReflectionHasValidAttenuation() {
        List<CnossosAttenuationOutput> favourable = reflectionPaths(run(6.0, true), true);
        assertEquals(1, favourable.size(), "the 6 m facade keeps a favourable reflection");
        CnossosAttenuationOutput reflection = favourable.get(0);
        // aDif must stay within the expected gain bound of a favourable reflection (eq. 2.5.20)
        assertTrue(Arrays.stream(reflection.aDif).allMatch(d -> d >= -18),
                "aDif of a favourable reflection must stay >= -18 dB");
        assertTrue(Arrays.stream(reflection.aGlobal).allMatch(d -> d < 0),
                "aGlobal must remain a negative (attenuation) value");
        assertTrue(Arrays.stream(reflection.aGlobalRaw).allMatch(d -> d < 0),
                "aGlobalRaw must remain a negative (attenuation) value");
    }
}
