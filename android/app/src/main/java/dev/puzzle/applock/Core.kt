package dev.puzzle.applock
import java.security.SecureRandom
object Core {
 init { System.loadLibrary("puzzle") }
 private val random=SecureRandom()
 private external fun drawNative(portraits:IntArray,items:IntArray,offsets:IntArray):IntArray?
 external fun answer(categories:IntArray, indices:IntArray):Int
 external fun matches(answer:Int, selection:Int):Boolean
 external fun edge(length:Int, edge:Int):Int

 private fun portraitGroups(tiles:List<Tile>)=tiles.withIndex()
  .filter{it.value.category==0}
  .groupBy{it.value.file.nameWithoutExtension.substringBeforeLast('-')}
  .values.filter{group->group.size==9&&group.map{it.value.file.nameWithoutExtension.substringAfterLast('-').toIntOrNull()}.toSet()==(0..8).toSet()}
  .map{group->group.sortedBy{it.value.file.nameWithoutExtension.substringAfterLast('-').toInt()}}
 fun ready(tiles:List<Tile>)=tiles.count{it.category==1}>=2&&portraitGroups(tiles).isNotEmpty()
 fun draw(tiles:List<Tile>):IntArray {
  val groups=portraitGroups(tiles)
  val items=tiles.indices.filter{tiles[it].category==1}.toIntArray()
  require(groups.isNotEmpty()&&items.size>=2){"请先导入至少1张人像和2张小物"}
  val portraits=groups.flatten().map{it.index}.toIntArray()
  val offsets=IntArray(8)
  offsets[0]=random.nextInt(groups.size);offsets[1]=random.nextInt(2)
  for(i in 0 until 3)offsets[2+i]=random.nextInt(9-i)
  for(i in 0 until minOf(3,items.size))offsets[5+i]=random.nextInt(items.size-i)
  return drawNative(portraits,items,offsets)?:error("出题失败")
 }
}
