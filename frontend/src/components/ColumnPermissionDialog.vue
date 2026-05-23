<template>
  <el-dialog v-model="visible" title="字段权限配置" width="600px">
    <p>字段权限配置功能（开发中）</p>
    <template #footer>
      <el-button @click="visible = false">关闭</el-button>
    </template>
  </el-dialog>
</template>
<script setup>
const visible = defineModel('visible')
</script>
