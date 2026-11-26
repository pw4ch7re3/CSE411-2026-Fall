val scalaVer = "2.12.21"

ThisBuild / scalaVersion := scalaVer

val sjcInputKey = {
  val sjc = inputKey[Unit]("Run sjc")
  sjc
}

lazy val commonSettings = Seq(
  organization := "CSE411",
  scalaVersion := scalaVer,
  scalacOptions ++= Seq(
    "-target:jvm-1.8",
    "-deprecation",
    "-Ydelambdafy:method",
    "-feature",
    "-unchecked"
  ),
  javacOptions ++= Seq("-source", "1.8", "-target", "1.8", "-g"),
  Compile / doc / javacOptions := Seq("-notimestamp", "-linksource"),
  libraryDependencies ++= Seq(
    "org.scala-lang.modules" %% "scala-java8-compat" % "0.9.1",
    "org.antlr" % "antlr4-runtime" % "4.13.1",
    "org.antlr" % "ST4" % "4.3.1",
    "org.antlr" % "antlr4" % "4.13.1",
    "org.ow2.asm" % "asm" % "8.0.1",
    "org.ow2.asm" % "asm-commons" % "8.0.1",
    "org.ow2.asm" % "asm-util" % "8.0.1",
    "org.eclipse.platform" % "org.eclipse.core.resources" % "3.13.700",
    "org.eclipse.platform" % "org.eclipse.core.runtime" % "3.18.0",
    "org.eclipse.platform" % "org.eclipse.equinox.app" % "1.4.500",
    "org.eclipse.jdt" % "org.eclipse.jdt.core" % "3.22.0",
    "com.novocode" % "junit-interface" % "0.11" % "test"
  ),
  testOptions += Tests.Argument(TestFrameworks.JUnit, "-v"),
  autoAPIMappings := true,
  crossPaths := false
)

lazy val sjc = (project in file("sjc"))
  .settings(commonSettings*)
  .settings(
    fullRunInputTask(sjcInputKey, Compile, "sjc.SJC")
  )

lazy val examples =
  (project in file("examples")).settings(commonSettings*).dependsOn(sjc)

lazy val simpleLexer =
  (project in file("simple-lexer"))
    .settings(commonSettings*)
    .settings(
      libraryDependencies += "junit" % "junit" % "4.13.2" % Test
    )

lazy val simpleLexerSubset =
  (project in file("simple-lexer-subset"))
    .settings(commonSettings*)
    .settings(
      libraryDependencies += "junit" % "junit" % "4.13.2" % Test
    )

lazy val topDownParser =
  (project in file("top-down-parser"))
    .settings(commonSettings*)
    .settings(
      libraryDependencies += "junit" % "junit" % "4.13.2" % Test,
      exportJars := false
    )
    .dependsOn(simpleLexerSubset)

lazy val bottomUpParser =
  (project in file("bottom-up-parser"))
    .settings(commonSettings*)
    .settings(
      libraryDependencies += "junit" % "junit" % "4.13.2" % Test,
      exportJars := false
    )
    .dependsOn(topDownParser, simpleLexerSubset)

lazy val esjcParser = {
  val `esjc-parser` =
    (project in file("esjc-parser")).settings(commonSettings*).dependsOn(sjc)
  `esjc-parser`
}

lazy val esjcAst = {
  val `esjc-ast` = (project in file("esjc-ast"))
    .settings(commonSettings*)
    .dependsOn(sjc, esjcParser)
  `esjc-ast`
}

lazy val esjcTypeChecker = {
  val `esjc-typechecker` = (project in file("esjc-typechecker"))
    .settings(commonSettings*)
    .dependsOn(sjc, esjcParser, esjcAst)
  `esjc-typechecker`
}

lazy val esjcCodeGen = {
  val `esjc-codegen` = (project in file("esjc-codegen"))
    .settings(commonSettings*)
    .dependsOn(sjc, esjcParser, esjcAst, esjcTypeChecker)
  `esjc-codegen`
}

lazy val esjcLlGen = {
  val `esjc-ll-gen` = (project in file("esjc-ll-gen"))
    .settings(commonSettings*)
    .dependsOn(sjc, esjcParser, esjcAst, esjcTypeChecker)
  `esjc-ll-gen`
}

lazy val sjcParser =
  (project in file("sjc-parser"))
    .settings(commonSettings*)
    .settings(
      libraryDependencies += "junit" % "junit" % "4.13.2" % Test
    )

lazy val sjcAst =
  (project in file("sjc-ast"))
    .settings(commonSettings*)
    .settings(
      libraryDependencies += "junit" % "junit" % "4.13.2" % Test
    )
    .dependsOn(sjcParser)

lazy val sjcSymbolTable =
  (project in file("sjc-symboltable"))
    .settings(commonSettings*)
    .settings(
      libraryDependencies += "junit" % "junit" % "4.13.2" % Test,
      exportJars := false
    )
    .dependsOn(sjcParser, sjcAst)

lazy val sjcTypeChecker =
  (project in file("sjc-typechecker"))
    .settings(commonSettings*)
    .settings(
      libraryDependencies += "junit" % "junit" % "4.13.2" % Test,
      exportJars := false
    )
    .dependsOn(sjcParser, sjcAst, sjcSymbolTable)

lazy val sjcLLGen =
  (project in file("sjc-ll-gen"))
    .settings(commonSettings: _*)
    .settings(
      libraryDependencies += "junit" % "junit" % "4.13.2" % Test
    )
    .dependsOn(sjcParser, sjcAst, sjcTypeChecker)

lazy val liveVars =
  (project in file("live-vars"))
    .settings(commonSettings: _*)
    .dependsOn(sjcLLGen)
