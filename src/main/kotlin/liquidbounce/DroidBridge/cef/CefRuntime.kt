package liquidbounce.DroidBridge.cef

import com.cinemamod.mcef.nativebridge.McefNative
import net.ccbluex.liquidbounce.config.ConfigSystem
import org.apache.logging.log4j.LogManager
import java.io.File
import java.security.MessageDigest

internal object CefRuntime {

    private val logger = LogManager.getLogger("LiquidBounce/DroidBridge/CEF")
    private val folder = ConfigSystem.rootFolder.resolve("droidbridge").resolve("cef")
    private val resource = "/natives/android-arm64/libmcef.so"
    // A distinct on-disk name keeps the JVM from treating this as the same native
    // library already loaded by the official liquidbounce-cef add-on.
    private val libraryName = "libmcef-droidbridge.so"
    private val endpoint = System.getProperty("droidbridge.cef.endpoint", "127.0.0.1:39090")

    var isInitialized = false
        private set

    var error: String? = null
        private set

    fun start() {
        if (isInitialized) {
            return
        }

        val library = extract()
        try {
            // Load the build bundled in this jar directly, under a unique on-disk
            // name. The official liquidbounce-cef add-on may already have loaded
            // a different libmcef.so and registered its methods against the same
            // McefNative class; running our JNI_OnLoad here re-registers every
            // native method against our signatures (fixing e.g. createBrowser).
            System.load(library.absolutePath)
            logger.info("Loaded MCEF native library from {}", library.absolutePath)
        } catch (error: UnsatisfiedLinkError) {
            throw IllegalStateException(
                "无法加载 MCEF native 库（${library.absolutePath}）。" +
                    "它依赖 libc++_shared.so，启动器需要已经加载过该库。" +
                    "原因：${error.message}",
                error
            )
        }

        folder.mkdirs()
        val code = McefNative.init(
            folder.resolve("runtime").absolutePath,
            folder.resolve("cache").absolutePath,
            null,
            true,
            endpoint
        )
        check(code == McefNative.OK) {
            "CEF 桥初始化失败（$code）：${McefNative.getLastError() ?: "未知错误"}。" +
                "请安装 MCEF Engine Plugin 0.19.0（MCEF 2.4.0，IPC 协议 2），" +
                "并先打开一次该插件以启动承载进程（$endpoint）；" +
                "mod 与插件版本必须一致，否则握手会被拒绝。"
        }

        isInitialized = true
        error = null
        logger.info("CEF bridge is ready through {}", endpoint)
    }

    fun stop() {
        if (!isInitialized) {
            return
        }
        runCatching { McefNative.shutdown() }
        isInitialized = false
    }

    private fun extract(): File {
        val bytes = CefRuntime::class.java.getResourceAsStream(resource)?.use { it.readBytes() }
            ?: error("DroidBridge 里没有 $resource")
        val hash = MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }
        val file = loadableFolder().resolve(hash.take(16)).resolve(libraryName)
        if (!file.isFile || file.length() != bytes.size.toLong()) {
            file.parentFile.mkdirs()
            val temporary = File(file.parentFile, "$libraryName.tmp")
            temporary.writeBytes(bytes)
            temporary.renameTo(file)
        }
        return file
    }

    private fun loadableFolder(): File {
        val writable = System.getenv("TMPDIR")?.takeIf(String::isNotBlank)
            ?: System.getProperty("java.io.tmpdir")?.takeIf(String::isNotBlank)
        return writable?.let { File(it, "droidbridge-cef") } ?: folder.resolve("lib")
    }

}
