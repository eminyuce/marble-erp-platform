package com.ozerler.marble.architecture;

import org.slf4j.Logger;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Controller;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.RestController;

import com.ozerler.marble.controller.AbstractController;
import com.ozerler.marble.repository.AbstractCustomRepository;
import com.ozerler.marble.repository.BaseRepository;
import com.ozerler.marble.service.AbstractService;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition;

@AnalyzeClasses(packages = "com.ozerler.marble", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchRule CONTROLLERS_DO_NOT_DEPEND_ON_REPOSITORIES = ArchRuleDefinition.noClasses()
            .that().resideInAPackage("..controller..")
            .should().dependOnClassesThat().resideInAPackage("..repository..");

    @ArchTest
    static final ArchRule SERVICES_DO_NOT_DEPEND_ON_CONTROLLERS = ArchRuleDefinition.noClasses()
            .that().resideInAPackage("..service..")
            .should().dependOnClassesThat().resideInAPackage("..controller..");

    /**
     * The entity package is {@code com.ozerler.marble.model}. Enums and API envelopes live in subpackages
     * and stay available to request parameters. JPA entities themselves must not reach a controller.
     */
    @ArchTest
    static final ArchRule CONTROLLERS_DO_NOT_DEPEND_ON_ENTITIES = ArchRuleDefinition.noClasses()
            .that().resideInAPackage("..controller..")
            .should().dependOnClassesThat().resideInAPackage("com.ozerler.marble.model");

    @ArchTest
    static final ArchRule CONTROLLERS_EXTEND_ABSTRACT_CONTROLLER = ArchRuleDefinition.classes()
            .that().resideInAPackage("..controller..")
            .and().areAnnotatedWith(Controller.class)
            .or().areAnnotatedWith(RestController.class)
            .should().beAssignableTo(AbstractController.class);

    @ArchTest
    static final ArchRule SERVICES_EXTEND_ABSTRACT_SERVICE = ArchRuleDefinition.classes()
            .that().resideInAPackage("..service..")
            .and().areAnnotatedWith(Service.class)
            .should().beAssignableTo(AbstractService.class);

    @ArchTest
    static final ArchRule JPA_REPOSITORIES_EXTEND_BASE_REPOSITORY = ArchRuleDefinition.classes()
            .that().resideInAPackage("..repository..")
            .and().areInterfaces()
            .and().areAssignableTo(JpaRepository.class)
            .should().beAssignableTo(BaseRepository.class);

    @ArchTest
    static final ArchRule CUSTOM_REPOSITORY_IMPLS_EXTEND_ABSTRACT_CUSTOM_REPOSITORY = ArchRuleDefinition.classes()
            .that().resideInAPackage("..repository..")
            .and().haveSimpleNameEndingWith("CustomImpl")
            .should().beAssignableTo(AbstractCustomRepository.class);

    @ArchTest
    static final ArchRule SLF4J_LOGGER_FIELDS_USE_LOMBOK_LOG_NAME = ArchRuleDefinition.noFields()
            .that().haveRawType(Logger.class)
            .should().notHaveName("log");
}
