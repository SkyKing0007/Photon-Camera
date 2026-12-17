package com.hinnka.mycamera.processor.experimentc.original129.raw

import java.io.File
import java.io.InputStream
import java.security.MessageDigest

internal object Iris27070ArchiveIntegrity {
    fun sha256(file:File,checkpoint:()->Unit={}):String=file.inputStream().use{sha256(it,checkpoint)}
    fun sha256(input:InputStream,checkpoint:()->Unit={}):String {
        val digest=MessageDigest.getInstance("SHA-256");val buffer=ByteArray(1024*1024)
        while(true){checkpoint();val n=input.read(buffer);if(n<0)break;digest.update(buffer,0,n)}
        return digest.digest().joinToString(""){"%02x".format(it)}
    }
}
