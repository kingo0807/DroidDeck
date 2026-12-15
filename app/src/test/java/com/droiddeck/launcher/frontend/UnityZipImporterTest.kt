package com.droiddeck.launcher.frontend

import com.droiddeck.launcher.core.GameEnvironment
import com.droiddeck.launcher.session.GameEnvironmentStore
import com.droiddeck.launcher.session.SessionPrefs
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class UnityZipImporterTest {
    private val app get() = RuntimeEnvironment.getApplication()
    @get:Rule val tmp = TemporaryFolder()

    @Before fun setUp() {
        AddedGamesPublisher.now = true
        SessionPrefs.setGameStorage(app, SessionPrefs.GAME_STORAGE_OFF, "")
        SessionPrefs.setAddedGamesDirs(app, emptyList())
    }

    private fun zip(name: String, entries: Map<String, ByteArray>): File {
        val file = File(tmp.root, name)
        ZipOutputStream(file.outputStream().buffered()).use { out ->
            for ((path, data) in entries) {
                out.putNextEntry(ZipEntry(path))
                out.write(data)
                out.closeEntry()
            }
        }
        return file
    }

    @Test fun importsTopLevelFolderWithUnityExe() {
        val zip = zip("Sample.zip", mapOf(
            "Sample/Sample.exe" to ByteArray(64),
            "Sample/UnityPlayer.dll" to ByteArray(16),
            "Sample/Sample_Data/globalgamemanagers" to ByteArray(8),
        ))
        val game = UnityZipImporter.import(app, zip)
        assertEquals("Sample", game.name)
        assertEquals("Sample.exe", game.exe.name)
        assertTrue(File(game.folder, "Sample_Data/globalgamemanagers").isFile)
        assertTrue(AddedGames.scan(app).any { it.folder == game.folder })
    }

    @Test fun importsFlatRootGame() {
        val zip = zip("Flat.zip", mapOf(
            "Flat.exe" to ByteArray(64),
            "Flat_Data/globalgamemanagers" to ByteArray(8),
        ))
        val game = UnityZipImporter.import(app, zip)
        assertEquals("Flat", game.folder.name)
        assertEquals("Flat.exe", game.exe.name)
        assertTrue(AddedGames.scan(app).any { it.folder == game.folder })
        assertNotNull(AddedGames.guestPath(app, game.exe))
    }

    @Test fun secondImportUsesANewFolder() {
        val zip = zip("Twice.zip", mapOf("Twice.exe" to ByteArray(64)))
        val first = UnityZipImporter.import(app, zip)
        val second = UnityZipImporter.import(app, zip)
        assertEquals("Twice", first.folder.name)
        assertEquals("Twice (2)", second.folder.name)
        assertNotEquals(first.folder, second.folder)
    }

    @Test fun rejectsZipSlipEntry() {
        val zip = zip("Slip.zip", mapOf("../outside.txt" to "oops".toByteArray()))
        val error = assertThrows(IOException::class.java) { UnityZipImporter.import(app, zip) }
        assertTrue(error.message.orEmpty().contains("unsafe", ignoreCase = true))
        assertFalse(File(app.getExternalFilesDir(null), "outside.txt").exists())
    }

    @Test fun importEnablesDirectLaunchWithoutSteam() {
        val zip = zip("Direct.zip", mapOf("Direct/Direct.exe" to ByteArray(64)))
        val game = UnityZipImporter.import(app, zip)
        val scope = UnityZipImporter.profileKey(game)
        assertTrue(GameEnvironment.gameNoSteam(GameEnvironmentStore.read(app), scope))
        assertTrue(UnityZipImporter.isManaged(app, game.folder))
        assertFalse(UnityZipImporter.isManaged(app, tmp.root))
    }
}
