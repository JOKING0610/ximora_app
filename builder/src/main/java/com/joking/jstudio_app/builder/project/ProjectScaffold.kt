package com.joking.jstudio_app.builder.project

import com.joking.jstudio_app.builder.domain.BuildLanguage
import com.joking.jstudio_app.builder.domain.BuildProject

object ProjectScaffold {

    fun scaffold(project: BuildProject): Map<String, String> {
        val packagePath = project.packageName.replace('.', '/')
        val compose = project.useCompose && project.language == BuildLanguage.KOTLIN
        val sourceFile: Pair<String, String> = when {
            compose -> "src/$packagePath/MainActivity.kt" to composeActivity(project.packageName)
            project.language == BuildLanguage.KOTLIN -> "src/$packagePath/MainActivity.kt" to kotlinActivity(project.packageName)
            else -> "src/$packagePath/MainActivity.java" to javaActivity(project.packageName)
        }
        return buildMap {
            put("AndroidManifest.xml", manifest(project, compose))
            put(sourceFile.first, sourceFile.second)
            if (!compose) put("res/layout/activity_main.xml", ACTIVITY_MAIN_LAYOUT)
            put("res/values/strings.xml", strings(project.name))
        }
    }

    private fun manifest(project: BuildProject, compose: Boolean): String {
        val theme = if (compose) "@android:style/Theme.Material.Light.NoActionBar"
        else "@android:style/Theme.Material.Light"
        return """
            <?xml version="1.0" encoding="utf-8"?>
            <manifest xmlns:android="http://schemas.android.com/apk/res/android"
                package="${project.packageName}">

                <uses-sdk
                    android:minSdkVersion="${project.minSdk}"
                    android:targetSdkVersion="${project.targetSdk}" />

                <application
                    android:label="@string/app_name"
                    android:theme="$theme">
                    <activity
                        android:name=".MainActivity"
                        android:exported="true">
                        <intent-filter>
                            <action android:name="android.intent.action.MAIN" />
                            <category android:name="android.intent.category.LAUNCHER" />
                        </intent-filter>
                    </activity>
                </application>

            </manifest>
        """.trimIndent()
    }

    private fun composeActivity(packageName: String): String = """
        package $packageName

        import android.os.Bundle
        import androidx.activity.ComponentActivity
        import androidx.activity.compose.setContent
        import androidx.compose.foundation.layout.Box
        import androidx.compose.foundation.layout.fillMaxSize
        import androidx.compose.material3.MaterialTheme
        import androidx.compose.material3.Text
        import androidx.compose.ui.Alignment
        import androidx.compose.ui.Modifier
        import androidx.compose.ui.res.stringResource
        import $packageName.R

        class MainActivity : ComponentActivity() {
            override fun onCreate(savedInstanceState: Bundle?) {
                super.onCreate(savedInstanceState)
                setContent {
                    MaterialTheme {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(stringResource(R.string.hello))
                        }
                    }
                }
            }
        }
    """.trimIndent()

    private fun kotlinActivity(packageName: String): String = """
        package $packageName

        import android.app.Activity
        import android.os.Bundle
        import $packageName.R

        class MainActivity : Activity() {
            override fun onCreate(savedInstanceState: Bundle?) {
                super.onCreate(savedInstanceState)
                setContentView(R.layout.activity_main)
            }
        }
    """.trimIndent()

    private fun javaActivity(packageName: String): String = """
        package $packageName;

        import android.app.Activity;
        import android.os.Bundle;

        public class MainActivity extends Activity {
            @Override
            protected void onCreate(Bundle savedInstanceState) {
                super.onCreate(savedInstanceState);
                setContentView(R.layout.activity_main);
            }
        }
    """.trimIndent()

    private fun strings(appName: String): String = """
        <?xml version="1.0" encoding="utf-8"?>
        <resources>
            <string name="app_name">${xmlEscape(appName)}</string>
            <string name="hello">Hello from ${xmlEscape(appName)}</string>
        </resources>
    """.trimIndent()

    private fun xmlEscape(value: String): String =
        value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    private val ACTIVITY_MAIN_LAYOUT = """
        <?xml version="1.0" encoding="utf-8"?>
        <LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
            android:layout_width="match_parent"
            android:layout_height="match_parent"
            android:orientation="vertical">

            <TextView
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:text="@string/hello" />

        </LinearLayout>
    """.trimIndent()
}
