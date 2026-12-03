package com.oms.bdd;

import org.junit.platform.suite.api.IncludeEngines;
import org.junit.platform.suite.api.SelectClasspathResource;
import org.junit.platform.suite.api.Suite;

/**
 * JUnit Platform suite running all feature files under {@code src/test/resources/features}.
 * Executed by maven-failsafe-plugin during {@code mvn verify}. Glue and report plugins are configured in
 * {@code src/test/resources/junit-platform.properties}; reports go to {@code target/cucumber-reports/}.
 */
@Suite
@IncludeEngines("cucumber")
@SelectClasspathResource("features")
public class CucumberIT {
}
