import java.io.File
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

fun main() {
    // 关键：这里的 key 和 iv 必须和您 build.gradle.kts 文件中的完全一致！
    val key = "kLpDm7dZ5t0/B?E(H+MbQeThVmYq3t6w".toByteArray()
    val iv = "aNdRgUjXn2r5u8x/".toByteArray()

    val inputFile = File("media.exolist.json")
    val outputFile = File("media.exolist.encrypted")

    if (!inputFile.exists()) {
        println("错误: 未在本文件夹中找到 media.exolist.json 文件！")
        println("请确保将 media.exolist.json 和此加密脚本放在同一个文件夹下。")
        return
    }

    try {
        val fileContent = inputFile.readText(Charsets.UTF_8)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val keySpec = SecretKeySpec(key, "AES")
        val gcmParameterSpec = GCMParameterSpec(128, iv)

        cipher.init(Cipher.ENCRYPT_MODE, keySpec, gcmParameterSpec)
        val encryptedData = cipher.doFinal(fileContent.toByteArray())

        outputFile.writeBytes(encryptedData)

        println("成功! 已将 'media.exolist.json' 加密为 'media.exolist.encrypted'。")
        println("\n下一步：")
        println("1. 请将新生成的 'media.exolist.encrypted' 文件，移动到您项目的 'app/src/main/assets' 文件夹中。")
        println("2. 在确认 App 可以正常使用加密文件后，您就可以安全地删除 assets 文件夹中的 'media.exolist.json' 了。")
        println("3. 随时可以告诉我，我会为您执行最后一步：修改 MainActivity.kt。")

    } catch (e: Exception) {
        println("加密过程中发生错误: ${e.message}")
        e.printStackTrace()
    }
}