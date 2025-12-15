# shell.nix

{ pkgs ? import (
    builtins.fetchTarball {
      url = "https://github.com/NixOS/nixpkgs/archive/25.11.tar.gz";
    }
  ) {}
}:

let
  jdkVersion=21;
  jdkPkg = pkgs."jdk${toString jdkVersion}";
in

pkgs.mkShell {
  name = "fx-g10-covariance-streaming-dev";

  buildInputs = with pkgs; [
    jdkPkg
    gradle
    gnuplot                    # For plotting Epps curves
    python3                    # For validation scripts
    python3Packages.pandas
    python3Packages.numpy
    python3Packages.matplotlib
  ];

  shellHook = ''
    export JAVA_HOME=${jdkPkg.home}
    export PATH=${jdkPkg.home}/bin:$PATH

    mkdir -p .gradle
    echo "org.gradle.java.home=$JAVA_HOME" > .gradle/gradle.properties

    echo "Java/Gradle dev shell ready."
    echo "JAVA_HOME = $JAVA_HOME"
    echo "Gradle version:"
    gradle --version | grep Gradle
  '';
}
