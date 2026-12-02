# phosit-validator
KoSIT Validator with ph-libs

## Scenario configurations

Module `phosit-validator-scenario`. Version 3 JAXB classes are the version independent model.

```java
// Read (validates against the XSD, returns null on error)
com.helger.phosit.validator.scenario.v2.Scenarios aV2 = new Scenario2Marshaller ().read (aPath);

// Convert, and check what version 3 still requires
var aV3 = ScenarioConverter.toVersion3 (aV2);
ErrorList aErrors = new ErrorList ();
ScenarioConverter.checkVersion3 (aV3, aErrors);

// Migrate a file, proposing missing coordinates
MigrationResult aResult = ScenarioMigration.toVersion3 (aPath, "com.example", "1.0.0", true);
```
