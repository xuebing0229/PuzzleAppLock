package dev.puzzle.applock
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color
import android.widget.*
import android.view.Gravity
import android.view.ViewGroup
class ChallengeView(context:Context,private val materials:Materials,private val passed:()->Unit,private val cancel:()->Unit):LinearLayout(context){
 private val grid=GridLayout(context).apply{columnCount=3;rowCount=3;alignmentMode=GridLayout.ALIGN_BOUNDS}
 private val message=TextView(context)
 private var answer=0;private var selected=0
 private fun dp(n:Int)=(n*resources.displayMetrics.density).toInt()
 init{
  orientation=VERTICAL;setPadding(dp(16),dp(16),dp(16),dp(16));setBackgroundColor(Color.WHITE)
  addView(TextView(context).apply{text="请选择所有人像碎片和相关小物";textSize=22f;setTextColor(Color.BLACK)})
  addView(grid,LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT))
  addView(message)
  addView(Button(context).apply{text="验证";setOnClickListener{if(Core.matches(answer,selected))passed()else{reload();message.text="验证未通过，请重试。"}}})
  addView(Button(context).apply{text="取消 / 返回";setOnClickListener{cancel()}})
  reload()
 }
 private fun reload(){
  grid.removeAllViews();selected=0
  val tiles=materials.tiles();val indices=Core.draw(tiles.size);answer=Core.answer(tiles.map{it.category}.toIntArray(),indices)
  val cell=minOf((resources.displayMetrics.widthPixels-dp(40))/3,dp(120)).coerceAtLeast(dp(32))
  for(i in 0..8){val bit=1 shl i
   val image=ImageView(context).apply{scaleType=ImageView.ScaleType.CENTER_CROP;setImageBitmap(BitmapFactory.decodeFile(tiles[indices[i]].file.path));setPadding(dp(3),dp(3),dp(3),dp(3));setBackgroundColor(Color.WHITE);contentDescription="图块 ${i+1}";setOnClickListener{selected=selected xor bit;setBackgroundColor(if(selected and bit!=0)0xff2277dd.toInt() else Color.WHITE);isSelected=selected and bit!=0}}
   grid.addView(image,GridLayout.LayoutParams().apply{width=cell;height=cell;setGravity(Gravity.CENTER)})
  }
 }
}
