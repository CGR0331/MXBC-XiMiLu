plugins {
    alias(libs.plugins.android.library)
}
android {

    namespace = "com.PengPaiOS4.app.provision"
    compileSdk = 37

    defaultConfig {
        minSdk = 35
    }

    buildFeatures {
        aidl = true
    }

    buildTypes {
        release {}
        create("beta") {}
        create("canary") {}
    }
    lint {
        toolchain {
            languageVersion = JavaLanguageVersion.of(25)
        }
    }
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

dependencies {
    api(projects.library.common)
    api(projects.library.libhook)
}
