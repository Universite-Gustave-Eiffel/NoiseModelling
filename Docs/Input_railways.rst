Railways
^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^

NoiseModelling is a tool for producing noise maps. To do so, at different stages of the process, the application needs input data, respecting a strict formalism.

Below are described the tables ``RAIL_SECTIONS`` and ``RAIL_TRAFFIC``. 

The other tables are accessible via the left menu in the ``Input tables & parameters`` section.

.. figure:: images/Input_tables/rails_banner.png
	:align: center

.. warning::
	In the lists below, the columns noted with ``*`` are mandatory

.. warning::
    The train speed is the lowest value of: track speed (``TRACKSPD``), commercial speed (``COMSPD``), train speed
    (``TRAINSPD``), and the maximum speed (``Vmax``) of the train type (as listed in the `RailwayVehiclesCnossos.json`_ file).

Railways sections
---------------------

* Table name : ``RAIL_SECTIONS``
* Description: contains all the sections of railways

Table definition
~~~~~~~~~~~~~~~~~~~

* ``THE_GEOM`` *
	* Description: Railway's geometry 
	* Type: Geometry (``LINESTRING`` or ``MULTILINESTRING``)
* ``IDSECTION`` *
	* Description: A section identifier (PRIMARY KEY)
	* Type: Integer
* ``NTRACK``
	* Description: Number of tracks. Optional: when the column is absent, 2 tracks are assumed. If present, must be a positive integer; NULL is rejected.
	* Type: Integer
* ``TRACKSPD`` *
	* Description: Maximum speed on the section *(in km/h)*
	* Type: Double
* ``TRANSFER``
	* Description: Track transfer function identifier, listed in the `RailwayEmissionCnossos.json`_ file
		* ``SNCF1`` = Mono-bloc sleeper on soft rail pad
		* ``SNCF2`` = Mono-bloc sleeper on medium rail pad
		* ``SNCF3`` = Mono-bloc sleeper on stiff rail pad
		* ``SNCF4`` = Bi-bloc sleeper on soft rail pad
		* ``SNCF5`` = Bi-bloc sleeper on medium rail pad
		* ``SNCF6`` = Bi-bloc sleeper on stiff rail pad
		* ``SNCF7`` = Wooden sleeper (Traverse en bois)
	* Type: Varchar
* ``ROUGHNESS``
	* Description: Rail roughness identifier, listed in the `RailwayEmissionCnossos.json`_ file
		* ``SNCF1`` = Classic lines
		* ``SNCF2`` = TGV (for France) lines
	* Type: Varchar
* ``IMPACT``
	* Description: Impact noise identifier, listed in the `RailwayEmissionCnossos.json`_ file. Empty, ``NULL`` or ``0`` means no impact noise; an identifier that is not in the file is an error.
		* ``SNCF1`` = Single joint, switch or crossing per 100 m (SNCF)
		* ``EU3`` = Single switch, joint or crossing per 100 m (CNOSSOS-EU)
		* ``NL_BB3_M2``, ``NL_BB3_M3``, ``NL_BB3_M4`` = Dutch jointed track, jointless switch and jointed switch
	* Type: Varchar
* ``CURVATURE``
	* Description: Section's curvature identifier
		* ``0`` = R > 500 m
		* ``1`` = 300 m < R < 500 m
		* ``2`` = R < 300 m
	* Type: Integer
* ``BRIDGE``
	* Description: Bridge transfer function identifier, listed in the `RailwayEmissionCnossos.json`_ file. Empty, ``NULL`` or ``0`` means no bridge noise; an identifier that is not in the file is an error.
		* ``EU3`` = Predominantly concrete or masonry bridges with any trackform
		* ``EU4`` = Predominantly steel bridges with ballasted track
		* ``NL_SN1`` to ``NL_SN9`` = Dutch bridge categories
	* Type: Varchar
* ``COMSPD``
	* Description: Commercial speed on the section *(in km/h)*. Optional; when the column is missing, ``NULL`` or ``0``, no commercial speed limit is applied (the train speed is the lowest of ``TRACKSPD``, ``TRAINSPD`` and ``Vmax``).
	* Type: Double
* ``PLATFORM``
	* Description: Railway platform identifier, listed in the `RailwayPlatforms.json`_ file. It defines the platform cross-section (track gauge, ballast shoulder, ground factors and rail height). Optional; when the column is absent or empty, the ``DEFAULT`` platform is used. This input only affects emission and propagation calculations; it does not modify the site topography or its land cover. To update those, use the ``Enrich Landcover with railways`` and ``Enrich DEM with railways`` blocks.
		* ``DEFAULT`` = Default SNCF platform on ballasted track
		* ``SNCF`` = SNCF platform
		* ``SNCF_LGV`` = SNCF LGV platform (track spacing 4.5 m from RailwayPlatforms.json)
	* Type: Varchar
* ``GS``
	* Description: Ground factor between the rails (``0`` = hard, ``1`` = soft). Optional; overrides the ``g3`` value of the selected platform. If the column is absent or ``NULL``, the selected platform's ``g3`` is used (``1`` for ``DEFAULT``).
	* Type: Double
* ``ISTUNNEL``
	* Description: Indicates whether the section is a tunnel or not (``0`` = no / ``1`` = yes)
	* Type: Boolean 
* ``TRACKSPC``
	* Description: Distance between parallel tracks *(in metres)*. Optional; when present and not NULL, it overrides the selected platform's ``trackspacing`` value. When absent or NULL, the selected platform's ``trackspacing`` is used.
	* Type: Double

Geometry modelling
~~~~~~~~~~~~~~~~~~~

The modeling of the geometry is identical to the road's one (see ":doc:`Input_roads`" page). The only difference is that the affected height is not 5cm by default. It depends on the model used (*e.g* in CNOSSOS: rolling noise = 0.05m / aerodynamic noise = 4m ).


----------------------------------


Railways traffic
---------------------

* Table name : ``RAIL_TRAFFIC``
* Description: contains all the railways traffic

Table definition
~~~~~~~~~~~~~~~~~~~

* ``IDTRAFFIC`` *
	* Description: A traffic identifier (PRIMARY KEY)
	* Type: Integer
* ``IDSECTION`` *
	* Description: A section identifier, referring to ``RAIL_SECTIONS`` table
	* Type: Integer
* ``TRAINTYPE`` *
	* Description: Type of vehicle, listed in the `RailwayTrainsets.json`_ file *(mainly for french SNCF)*
	* Type: Varchar
* ``TRAINSPD`` *
	* Description: Maximum train speed *(in km/h)*
	* Type: Double
* ``TDAY``
	* Description: Hourly average train count, during the day (6-18h)
	* Type: Integer
* ``TEVENING``
	* Description: Hourly average train count, during the evening (18-22h)
	* Type: Integer
* ``TNIGHT``
	* Description: Hourly average train count, during the night (22-6h)
	* Type: Integer


.. _RailwayEmissionCnossos.json : https://github.com/Universite-Gustave-Eiffel/NoiseModelling/tree/main/noisemodelling-emission/src/main/resources/org/noise_planet/noisemodelling/emission/railway/RailwayEmissionCnossos.json
.. _RailwayVehiclesCnossos.json : https://github.com/Universite-Gustave-Eiffel/NoiseModelling/tree/main/noisemodelling-emission/src/main/resources/org/noise_planet/noisemodelling/emission/railway/RailwayVehiclesCnossos.json
.. _RailwayTrainsets.json : https://github.com/Universite-Gustave-Eiffel/NoiseModelling/tree/main/noisemodelling-emission/src/main/resources/org/noise_planet/noisemodelling/emission/railway/RailwayTrainsets.json
.. _RailwayPlatforms.json : https://github.com/Universite-Gustave-Eiffel/NoiseModelling/tree/main/noisemodelling-emission/src/main/resources/org/noise_planet/noisemodelling/emission/railway/RailwayPlatforms.json

