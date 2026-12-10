package dev.puzzle.applock
import java.security.SecureRandom
object Core {
 init { System.loadLibrary("puzzle") }
 private val random=SecureRandom()
 external fun draw(count:Int, offsets:IntArray):IntArray?
 external fun answer(categories:IntArray, indices:IntArray):Int
 external fun matches(answer:Int, selection:Int):Boolean
 external fun edge(length:Int, edge:Int):Int
 fun draw(count:Int):IntArray {
  require(count>=9){"至少需要9个素材图块"}
  return draw(count,IntArray(9){random.nextInt(count-it)}) ?: error("出题失败")
 }
}
