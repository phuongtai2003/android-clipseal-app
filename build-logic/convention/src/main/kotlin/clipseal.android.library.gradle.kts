plugins {
    id("com.android.library")
}

configureAndroid()

android {
    namespace = "app.clipseal" + path.replace(':', '.').replace('-', '.')
}
