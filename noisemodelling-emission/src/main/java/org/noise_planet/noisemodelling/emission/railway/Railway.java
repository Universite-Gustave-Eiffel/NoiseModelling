/**
 * NoiseModelling is a library capable of producing noise maps. It can be freely used either for research and education, as well as by experts in a professional use.
 * <p>
 * NoiseModelling is distributed under GPL 3 license. You can read a copy of this License in the file LICENCE provided with this software.
 * <p>
 * Official webpage : http://noise-planet.org/noisemodelling.html
 * Contact: contact@noise-planet.org
 */

package org.noise_planet.noisemodelling.emission.railway;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.NullNode;
import org.noise_planet.noisemodelling.emission.utils.UriUtils;

import java.io.IOException;
import java.io.InputStream;
import java.util.Iterator;
import java.util.Map;

/**
 * Railway noise evaluation from Cnossos reference : COMMISSION DIRECTIVE (EU) 2015/996
 * of 19 May 2015 establishing common noise assessment methods according to Directive 2002/49/EC
 * of the European Parliament and of the Council
 * amending, for the purposes of adapting to scientific and technical progress, Annex II to
 * Directive 2002/49/EC of the European Parliament and of the Council as regards
 * common noise assessment methods
 * part 2.3. Railway noise
 * Return the dB value corresponding to the parameters
 * @author Adrien Le Bellec, Université Gustave Eiffel
 * @author Olivier Chiello, Université Gustave Eiffel
 */

public class Railway {
    /**
     * Sentinel speed (km/h) used when no speed limit is known. It is high enough not to
     * constrain real railway traffic, while avoiding {@code infinity} in downstream maths.
     */
    public static final double NO_SPEED_LIMIT = 999.;

    private JsonNode railWayData;
    private JsonNode vehicleData;
    private JsonNode trainsetData;

    private static JsonNode parse(InputStream inputStream) {
        try {
            ObjectMapper mapper = new ObjectMapper();
            return mapper.readTree(inputStream);
        } catch (IOException ex) {
            return NullNode.getInstance();
        }
    }

    public static <T> Iterable<T> iteratorToIterable(Iterator<T> iterator) {
        return () -> iterator;
    }

    /**
     * Retrieves an InputStream from a resource string, which can either be a URI or a classpath resource.
     * If the resource string represents a valid URI, the input stream is opened from the URI.
     * Otherwise, the input stream is retrieved from the classpath using the resource string.
     *
     * @param resource the resource string, which can be a URI or a classpath resource
     * @return the InputStream corresponding to the resource
     * @throws IOException if the resource cannot be found or accessed
     */
    public static InputStream getStreamFromResourceString(String resource) throws IOException {
        if (UriUtils.isValidUri(resource)) {
            return UriUtils.openSafeStream(resource);
        } else {
            InputStream stream = Railway.class.getResourceAsStream(resource);
            if (stream == null) {
                throw new IOException("Resource not found: " + resource);
            }
            return stream;
        }
    }

    public void setVehicleDataFile(String VehicleData) throws IOException {
        try (InputStream stream = getStreamFromResourceString(VehicleData)) {
             this.vehicleData = parse(stream);
        }
    }

    public void setTrainSetDataFile(String trainsetResource) throws IOException {
        try (InputStream stream = getStreamFromResourceString(trainsetResource)) {
            this.trainsetData = parse(stream);
        }
    }
    public void setRailwayDataFile(String railwayResource) throws IOException {
        try (InputStream stream = getStreamFromResourceString(railwayResource)) {
            this.railWayData = parse(stream);
        }
    }

    public JsonNode fetchNode(JsonNode node, String key) {
        JsonNode result = node.get(key);
        if(result == null) {
            throw new IllegalArgumentException(String.format("Key '%s' not found, must be one of:\n -%s", key,
                    String.join("\n -", iteratorToIterable(node.fieldNames()))));
        }
        return result;
    }

    /**
     * Fetches a track component that a section may leave out, such as the bridge or the impact noise.
     * @param section name of the "Track" section of the railway data file
     * @param id component identifier. Null or blank means none, as do "0" and "0.0" (numeric columns)
     *           unless the data file defines them
     * @return the node of the component, or null for none
     * @throws IllegalArgumentException if the identifier is not in the railway data file
     */
    public JsonNode getOptionalTrackNode(String section, String id) {
        JsonNode components = getRailWayData().get("Track").get(section);
        if (id == null || id.isBlank() || ((id.equals("0") || id.equals("0.0")) && !components.has(id))) {
            return null;
        }
        return fetchNode(components, id);
    }

    public JsonNode getVehicleNode(String typeVehicle) {
        JsonNode vehicle = vehicleData.get(typeVehicle);
        if (vehicle == null) {
            throw new IllegalArgumentException(String.format("Vehicle %s not found must be one of :\n -%s", typeVehicle,
                    String.join("\n -", iteratorToIterable(vehicleData.fieldNames()))));
        }
        return vehicle;
    }

    /**
     * Get the CNOSSOS coefficients from a specific file version (French have their own CNOSSOS coefficients).
     * @return get the CNOSSOS Coefficients
     */
    public JsonNode getRailWayData() {
        return this.railWayData;
    }

    /**
     * Get the vehicles attributes
     * @return Coefficients related to the characteristics of vehicles
     */
    public JsonNode getVehicleData() {
        return this.vehicleData;
    }

    /**
     * Specific to French adaptation of the CNOSSOS method
     * Get the SNCF composition of a train (one train can contains one or more vehicles)
     * @return SNCF composition of a train
     */
    public JsonNode getTrainsetData() {
        return this.trainsetData;
    }

    /**
     * Get vehicle from a trainset
     * @param trainName Name of a Trainset
     * @return a map of  vehicles , number of vehicles
     */
    public Map<String, Integer> getVehicleFromTrainset(String trainName) {
        Map<String, Integer> vehicles = null;
        for (Iterator<Map.Entry<String, JsonNode>> it = getTrainsetData().fields(); it.hasNext(); ) {
            Map.Entry<String, JsonNode> elt = it.next();
            if (trainName.equals(elt.getKey())) {

                ObjectMapper mapper = new ObjectMapper();
                vehicles = mapper.convertValue(elt.getValue(), new TypeReference<Map<String, Integer>>() {
                });
                break;
            }
        }
        return vehicles;
    }


    /**
     * Find if a specific vehicle is in the Vehicle List
     * @param vehicleName Name of a Vehicle
     * @return true if in list
     */
    public boolean isInVehicleList(String vehicleName) {
        boolean inlist = false;
        for (Iterator<Map.Entry<String, JsonNode>> it = getVehicleData().fields(); it.hasNext(); ) {
            Map.Entry<String, JsonNode> elt = it.next();
            if (vehicleName.equals(elt.getKey())) {
                inlist = true;
                break;
            }
        }
        return inlist;
    }



    /**
     * Evaluate the sound level for one Vehicle
     * @param vehicleParameters Vehicle Noise emission parameters
     * @param trackParameters Track Noise emission parameters
     * constant speed
     *
     * @return LWRoll / LWTraction A and B / LWAerodynamic A and B / LWBridge level in dB
     * @throws IOException io exception
     **/
    public RailWayParameters evaluate(RailwayVehicleParameters vehicleParameters, RailwayTrackParameters trackParameters) throws IOException {

        String typeVehicle = vehicleParameters.getTypeVehicle();
        double speedVehicle = vehicleParameters.getSpeedVehicle();
        double vehPerHour = vehicleParameters.getNumberVehicle();

        boolean isTunnel = trackParameters.getIsTunnel();

        if (isTunnel) {
            RailWayParameters lWRailWay = new RailWayParameters();
            return lWRailWay;
        } else {
            RailWayParameters lWRailWay = new RailWayParameters();
            return lWRailWay;
        }
    }


}


