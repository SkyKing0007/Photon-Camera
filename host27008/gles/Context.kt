package android.content
class Context(val root:java.io.File){val applicationContext get()=this;val assets=Assets(root)}
class Assets(val root:java.io.File){fun open(name:String)=java.io.File(root,name).inputStream()}
