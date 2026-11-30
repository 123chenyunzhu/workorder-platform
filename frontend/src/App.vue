<script setup>
import zhCn from 'element-plus/es/locale/lang/zh-cn'
</script>

<template>
  <!-- 按需注册组件后，中文文案（分页、日期选择）改由 ConfigProvider 注入 -->
  <el-config-provider :locale="zhCn">
    <router-view />
  </el-config-provider>
</template>
