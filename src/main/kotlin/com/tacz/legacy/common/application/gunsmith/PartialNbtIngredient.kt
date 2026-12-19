package com.tacz.legacy.common.application.gunsmith

import net.minecraft.item.ItemStack
import net.minecraft.item.crafting.Ingredient
import net.minecraft.nbt.NBTBase
import net.minecraft.nbt.NBTTagByte
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.nbt.NBTTagDouble
import net.minecraft.nbt.NBTTagFloat
import net.minecraft.nbt.NBTTagInt
import net.minecraft.nbt.NBTTagList
import net.minecraft.nbt.NBTTagLong
import net.minecraft.nbt.NBTTagShort
import net.minecraftforge.oredict.OreDictionary

/**
 * 1.12.2 等价于高版本 Forge 的 `forge:partial_nbt` ingredient。
 *
 * 实现来源：Greenball233 分支（GPL-3.0），并入本仓库提交 6ccd558。
 *
 * 匹配规则：
 * - item / meta 相同（meta 支持 32767 通配）；
 * - 物品 NBT 包含配方指定 NBT 的所有键值，允许物品带额外 NBT；
 * - compound 递归子集匹配，list 要求长度一致并逐项递归匹配，数值类型宽松相等。
 */
internal class PartialNbtIngredient(
    private val requiredStack: ItemStack,
    private val requiredTag: NBTTagCompound?,
) : Ingredient(requiredStack) {

    override fun apply(target: ItemStack?): Boolean {
        if (target == null || target.isEmpty) {
            return false
        }
        if (target.item !== requiredStack.item) {
            return false
        }
        val requiredMeta = requiredStack.itemDamage
        if (requiredMeta != OreDictionary.WILDCARD_VALUE && target.itemDamage != requiredMeta) {
            return false
        }
        val expected = requiredTag ?: return true
        if (expected.keySet.isEmpty()) {
            return true
        }
        val actual = target.tagCompound ?: return false
        return compoundContains(expected, actual)
    }

    override fun isSimple(): Boolean = false

    private fun compoundContains(expected: NBTTagCompound, actual: NBTTagCompound): Boolean {
        for (key in expected.keySet) {
            val expectedValue = expected.getTag(key) ?: return false
            val actualValue = actual.getTag(key) ?: return false
            if (!nbtContains(expectedValue, actualValue)) {
                return false
            }
        }
        return true
    }

    private fun nbtContains(expected: NBTBase, actual: NBTBase): Boolean {
        val expectedNumber = primitiveNumber(expected)
        val actualNumber = primitiveNumber(actual)
        if (expectedNumber != null && actualNumber != null) {
            return expectedNumber == actualNumber
        }
        if (expected.id != actual.id) {
            return false
        }
        return when (expected.id.toInt()) {
            9 -> listContains(expected as NBTTagList, actual as NBTTagList)
            10 -> compoundContains(expected as NBTTagCompound, actual as NBTTagCompound)
            else -> expected == actual
        }
    }

    private fun listContains(expected: NBTTagList, actual: NBTTagList): Boolean {
        val size = expected.tagCount()
        if (size != actual.tagCount()) {
            return false
        }
        for (index in 0 until size) {
            val expectedElement = expected.get(index) ?: return false
            val actualElement = actual.get(index) ?: return false
            if (!nbtContains(expectedElement, actualElement)) {
                return false
            }
        }
        return true
    }

    private fun primitiveNumber(tag: NBTBase): Double? = when (tag.id.toInt()) {
        1 -> (tag as NBTTagByte).byte.toDouble()
        2 -> (tag as NBTTagShort).short.toDouble()
        3 -> (tag as NBTTagInt).int.toDouble()
        4 -> (tag as NBTTagLong).long.toDouble()
        5 -> (tag as NBTTagFloat).float.toDouble()
        6 -> (tag as NBTTagDouble).double
        else -> null
    }
}

/**
 * 保留子 ingredient 匹配语义的组合 ingredient（数组写法）。
 * 原实现会合并 matchingStacks 成简单 Ingredient，导致其中的 partial NBT 条件丢失。
 *
 * 实现来源：Greenball233 分支（GPL-3.0），并入本仓库提交 6ccd558。
 */
internal class AnyIngredient(
    private val children: List<Ingredient>,
) : Ingredient(0) {

    private val mergedStacks: Array<ItemStack> by lazy {
        children.flatMap { child -> child.matchingStacks.toList() }.toTypedArray()
    }

    override fun getMatchingStacks(): Array<ItemStack> = mergedStacks

    override fun apply(target: ItemStack?): Boolean {
        if (target == null) {
            return false
        }
        return children.any { child -> child.apply(target) }
    }

    override fun isSimple(): Boolean = false
}
