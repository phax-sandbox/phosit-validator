# Differences to the KoSIT validator

Baseline: KoSIT validator branch `2.x`, commit `a6c34994`.

## Scope

Ported: everything up to the core engine. Not ported: CLI, server, client and distribution.

## Structure

| KoSIT module | phosit-validator |
|---|---|
| `base`, `jaxb`, `svrl` | removed, replaced by ph libraries |
| `conformatron` | the external artifact `org.conformatron:conformatron-api` |
| `conformatron-impl`, `api`, `cvr`, `schematron`, `core` | `phosit-validator-core` |
| `xvrl` | `phosit-validator-xvrl`: generated classes instead of a hand written model |
| `scenario` | `phosit-validator-scenario` |
| `test-data` | `phosit-validator-testdata` |

## Replacements

| Concern | Now |
|---|---|
| DVR coordinates, versions, pseudo versions | ph-diver |
| JAXB reading, writing and namespace prefixes | ph-jaxb `GenericJAXBMarshaller` |
| SVRL | ph-schematron `SVRLMarshaller` |
| Schematron compilers | ph-schematron (SchXslt, SchXslt2, ISO Schematron); the XSLT 1 pipeline of SchXslt and the query language binding checks are own code |
| Errors of the scenario conversion | ph-diagnostics `SingleError` and `ErrorList` |
| String, stream, URI and XML helpers | ph-commons; archive URI handling is own code |

## API

* The engine is `ConformanceValidator`, a run ends in a `ValidationResult`.
* Configurations are loaded with `ScenarioLoader`.
* The generated version 3 JAXB classes are the version independent scenario model; version 2 is converted into them.
* The engine identity is set with `setEngineInformation (name, version)`.
* Not carried over: the configuration builder API, precompiled artifacts handed in by the caller, custom resolving
  strategies and Schematron compilers, a caller supplied Saxon `Processor`, the `ValidationEngine` and
  `EngineInformation` interfaces, and temporary files for large inputs (everything is read into memory).
* `ReadResource.of (File)` and `of (URI)` throw `UncheckedIOException`.

## Behaviour

* The engine names itself "phosit Validator".
* Compiled Schematrons are cached as compiled executables; KoSIT caches the XSLT and compiles it on every use.
* SchXslt2 has the version that ph-schematron 10.3.6 brings (1.11.3 instead of 1.11.2).
* A `DOCTYPE` in a scenario configuration is rejected.
* Invalid configuration files are reported with a different exception or message. An ill-formed one gives an
  `IllegalStateException` with the parser message instead of a `NullPointerException`.
* For a configuration of the unsupported version 1 that is ill-formed, the root namespace is not reported anymore.
* Messages containing `emph`, `span` or `dir` yield their text instead of Java object names. The blanks between the
  parts are still lost.
* Converting version 3 to version 2 reports one information per dropped coordinate instead of one count, and does not
  warn about requirements or XML scenario references on XML scenarios.
* The scenario conversion always needs an `ErrorList`.
* Written configurations may use a self closing `requirement` element.
* The typo "unsing" in the Schematron compile error is fixed.
* A report of a run applying several scenarios contains the same `xml:id` several times, as in KoSIT.
  `CVRProfile` ignores that violation.

## Comparison

Both engines were run on 1419 cases: test data configurations of version 2 and 3, generated configurations for every
Schematron compiler, ad hoc rule sets and XRechnung configurations. 1362 match in decision and report after
normalising timestamps, engine identity, Saxon version and stack traces.
Jar repositories, the resolving modes `STRICT_LOCAL` and `ALLOW_REMOTE` and engines over several configurations were
not part of it.

## Tests

Dropped: tests of utility code that ph libraries replace, tests of the API that was not carried over, and the
XRechnung end-to-end runner and example writers. Most ported tests still use the KoSIT naming and AssertJ.
