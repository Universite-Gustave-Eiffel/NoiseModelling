Add a propagation model
^^^^^^^^^^^^^^^^^^^^^^^^^

This page is intended for non-expert developers that would like to implement a new propagation model in NoiseModelling while having a moderate knowledge of the code base.

.. warning:: The CNOSSOS propagation model is currently the only one that is made accessible to the end users through the blocks and the graphical user interface.

How to implement a new propagation model?
~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~

1.  Create a new subpackage for your model in  ``noisemodelling-propagation/src/main/java/org/noise_planet/noisemodelling/propagation``. Your model classes will be located in this subpackage. Apart from the tests you shouldn't have to edit any class out of this subpackage.
2. Create your propagation model main class (see ``propagation/template/TemplatePropagationModel.java`` for a minimal template and ``propagation/cnossos/CnossosPropagationModel.java`` for a real world implementation). It implements the ``PropagationModel`` interface. Consequently, the ``initialize`` and  ``computeAttenuation`` methods must be implemented.

    .. hint:: - An instance of this class is created for each receiver and is managed by a single thread.

        - The ``initialize`` method is called each time a new cut plane is detected.

        - The ``computeAttenuation`` method is called, for a given cut plane, for each period. it returns a list of ``AttenuationOutput`` objects.

3. Create the factory class used to declare your propagation model and its input parameters (see ``propagation/template/TemplatePropagationModelFactory.java`` or ``propagation/cnossos/CnossosPropagationModelFactory.java``).  It implements the ``PropagationModelFactory`` interface. Consequently, the ``createPropagationModel`` and  ``createAttenuationParameters`` methods must be implemented.
4. Create the class used to store the input parameters of your propagation model (see ``propagation/template/TemplateAttenuationParameters.java`` for a minimal template and ``propagation/cnossos/CnossosAttenuationParameters.java`` for a real world implementation). It inherit from the ``AttenuationParameters`` class. Once this class already defines several generic input parameters, your child class can potentially be left empty.
5. [Optional] By default, a propagation model returns ``AttenuationOutput`` objects. However, if you want to return outputs specific to your model, you can define a child class (see ``propagation/cnossos/CnossosAttenuationOutput.java``.

How to test your implementation?
~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~

Your implementation can be tested at different levels:

- From inside the propagation module, with no database connection, see ``noisemodelling-propagation/src/test/java/org/noise_planet/noisemodelling/propagation/AttenuationComputeOutputTemplateTest.java``.

    - With a single cut plane as input, see ``testPropagationModelFromCutProfile()``,

    - With a propagation scene as input, see ``testPropagationModelFromScene``.

- Through a database, see ``testTemplatePropagationModel()`` in ``noisemodelling-jdbc/src/test/java/org/noise_planet/noisemodelling/jdbc/NoiseMapByReceiverMakerTest.java``.

How to make your model available to the users?
~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~

Stay tuned...