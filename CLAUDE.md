# Notes for Claude

## Coverage

Codecov judges coverage; `codecov.yml` sets its targets. Bring in no second coverage tool.

- Before pushing, run the tests with JaCoCo for each module you changed, for example
  `./gradlew :generator:test :generator:jacocoTestReport`, or `../gradlew test jacocoTestReport` in
  `gradle-plugin`, which is a build of its own. Read the changed lines in
  `build/reports/jacoco/test/jacocoTestReport.xml` and add tests for those not covered, so the
  changed lines reach the patch target.
- Plug-in code that only runs when a build runs, such as a task's `doFirst`, `doLast` and lazy
  providers, is not run by `ProjectBuilder`: test it by running the task's actions or reading its
  inputs. Tests on `GradleRunner` run in another process and count for nothing.
- Code moved to another file counts as changed lines too.

## File length

At most 400 lines per code file, every line counted (see README, Conventions). Run
`./gradlew checkFileLength` before committing.
