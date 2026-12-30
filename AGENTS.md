# Notes for coding agents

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

## Commits and pull requests

- `main` is protected: every change goes through a pull request, which is squash-merged once the
  "Gradle build" and "VS Code extension" checks pass.
- The title of a pull request says what changes in plain words, such as "Slim the generator and
  move the test examples to src/test/antlr4ide".
- The plan, its phases, milestones and steps live only in planning documents outside the
  repository. Code, documentation, commit subject lines and pull request titles never name or
  number them.
- The first line of a pull request's description names, in full, the work package, milestone,
  stage or phase of the plan it belongs to: its number and its whole title as the plan gives them
  at the time, with every level down to the part the pull request does.
- Commit messages are plain sentences, without prefixes such as `feat:`, and say why as well as
  what. A commit message may name the plan item the same way, as the first line of its body after
  the subject line, never in the subject line itself.
