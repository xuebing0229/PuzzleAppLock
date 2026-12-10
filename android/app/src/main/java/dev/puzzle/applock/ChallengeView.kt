package dev.puzzle.applock
import android.content.Context
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.graphics.BitmapFactory
import android.graphics.Color
import android.widget.*
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
class ChallengeView(context:Context,private val materials:Materials,private val passed:()->Unit,private val cancel:()->Unit):LinearLayout(context){
 // Size the tiles from the measured content width, not the device screen.
 // Both the preview dialog and the full-screen overlay use this same grid.
 private val grid=object:GridLayout(context){
  override fun onMeasure(widthMeasureSpec:Int,heightMeasureSpec:Int){
   val available=if(View.MeasureSpec.getMode(widthMeasureSpec)==View.MeasureSpec.UNSPECIFIED)dp(360) else View.MeasureSpec.getSize(widthMeasureSpec)
   val cell=minOf(available/3,dp(120)).coerceAtLeast(1)
   for(i in 0 until childCount){
    val params=getChildAt(i).layoutParams
    if(params.width!=cell||params.height!=cell){params.width=cell;params.height=cell;getChildAt(i).layoutParams=params}
   }
   val square=View.MeasureSpec.makeMeasureSpec(cell*3,View.MeasureSpec.EXACTLY)
   super.onMeasure(square,square)
  }
 }.apply{columnCount=3;rowCount=3;alignmentMode=GridLayout.ALIGN_BOUNDS;useDefaultMargins=false}
 private val message=TextView(context)
 private var answer=0;private var selected=0
 private fun dp(n:Int)=(n*resources.displayMetrics.density).toInt()
 init{
  orientation=VERTICAL;setPadding(dp(16),dp(16),dp(16),dp(16));setBackgroundColor(Color.WHITE)
  addView(TextView(context).apply{text=context.assets.open("challenge_prompt.txt").bufferedReader(Charsets.UTF_8).use{it.readText().trim()};textSize=22f;setTextColor(Color.BLACK)})
  addView(grid,LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT).apply{gravity=Gravity.CENTER_HORIZONTAL})
  addView(message)
  addView(Button(context).apply{text="验证";setOnClickListener{if(Core.matches(answer,selected))passed()else{reload();message.text="验证未通过，请重试。"}}})
  addView(Button(context).apply{text="返回";setOnClickListener{cancel()}})
  reload()
 }
 private fun bounce(tile:View){
  ObjectAnimator.ofPropertyValuesHolder(tile,
   PropertyValuesHolder.ofFloat(View.SCALE_X,tile.scaleX,0.92f,1.015f,1f),
   PropertyValuesHolder.ofFloat(View.SCALE_Y,tile.scaleY,0.92f,1.015f,1f)
  ).apply{duration=210;setAutoCancel(true);start()}
 }
 private fun reload(){
  grid.removeAllViews();selected=0
  val tiles=materials.tiles();val indices=Core.draw(tiles);answer=Core.answer(tiles.map{it.category}.toIntArray(),indices)
  for(i in 0..8){val bit=1 shl i
   val image=ImageView(context).apply{scaleType=ImageView.ScaleType.CENTER_CROP;setImageBitmap(BitmapFactory.decodeFile(tiles[indices[i]].file.path));setPadding(dp(3),dp(3),dp(3),dp(3));setBackgroundColor(Color.WHITE);contentDescription="图块 ${i+1}";setOnClickListener{selected=selected xor bit;setBackgroundColor(if(selected and bit!=0)0xff2277dd.toInt() else Color.WHITE);isSelected=selected and bit!=0;bounce(this)}}
   grid.addView(image,GridLayout.LayoutParams(GridLayout.spec(i/3),GridLayout.spec(i%3)).apply{width=0;height=0;setGravity(Gravity.CENTER)})
  }
 }
}
