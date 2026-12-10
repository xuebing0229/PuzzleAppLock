package dev.puzzle.applock
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.util.UUID
data class Tile(val file:File,val category:Int)
class Materials(private val context:Context){
 val names=listOf("portrait","item","decoy")
 fun tiles()=names.flatMapIndexed{i,name->File(context.filesDir,name).listFiles()?.filter{it.extension=="png"}?.sortedBy{it.name}?.map{Tile(it,i)} ?: emptyList()}
 fun clear(){names.forEach{File(context.filesDir,it).deleteRecursively()}}
 fun import(uri:Uri,category:Int){
  val opts=BitmapFactory.Options().apply{inJustDecodeBounds=true}
  context.contentResolver.openInputStream(uri)?.use{BitmapFactory.decodeStream(it,null,opts)}
  require(opts.outWidth>0&&opts.outHeight>0){"无法读取图片"}
  var sample=1;while(maxOf(opts.outWidth,opts.outHeight)/sample>1600)sample*=2
  val bmp=context.contentResolver.openInputStream(uri)?.use{BitmapFactory.decodeStream(it,null,BitmapFactory.Options().apply{inSampleSize=sample})} ?: error("无法读取图片")
  val written=mutableListOf<File>()
  try{
   require(category!=0 || bmp.width>=3&&bmp.height>=3){"人像尺寸过小"}
   val dir=File(context.filesDir,names[category]).apply{mkdirs()}
   val id=UUID.randomUUID().toString()
   repeat(if(category==0)9 else 1){i->
    val tile=if(category==0){val x=i%3;val y=i/3;val l=Core.edge(bmp.width,x);val t=Core.edge(bmp.height,y);Bitmap.createBitmap(bmp,l,t,Core.edge(bmp.width,x+1)-l,Core.edge(bmp.height,y+1)-t)}else bmp
    val scale=minOf(1.0,384.0/maxOf(tile.width,tile.height))
    val resized=if(scale<1)Bitmap.createScaledBitmap(tile,maxOf(1,(tile.width*scale).toInt()),maxOf(1,(tile.height*scale).toInt()),true)else tile
    try{val f=File(dir,"$id-$i.png");written.add(f);f.outputStream().use{check(resized.compress(Bitmap.CompressFormat.PNG,100,it))}}
    finally{if(resized!==tile)resized.recycle();if(tile!==bmp)tile.recycle()}
   }
  }catch(e:Exception){written.forEach{it.delete()};throw e}finally{bmp.recycle()}
 }
}
