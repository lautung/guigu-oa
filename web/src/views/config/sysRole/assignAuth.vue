<template>
  <div class="ls-page ls-page--narrow">
    <PageHeader
      title="菜单授权"
      subtitle="勾选该角色可访问的目录、菜单与按钮权限节点"
      show-back
      @back="$router.push(sysRolePath())"
    >
      <template #badge>
        <el-tag v-if="roleName" type="primary" effect="plain" class="role-name"
          >角色：{{ roleName }}</el-tag
        >
        <span v-else class="role-name">角色：{{ roleName }}</span>
      </template>
      <template #actions>
        <div class="actions">
          <el-button @click="$router.push(sysRolePath())">返回</el-button>
          <el-button type="primary" :loading="saving" @click="save">保存</el-button>
        </div>
      </template>
    </PageHeader>

    <DataCard title="权限节点树">
      <el-tree
        ref="tree"
        :data="menuTree"
        node-key="id"
        show-checkbox
        check-strictly
        default-expand-all
        :props="treeProps"
      />
    </DataCard>
  </div>
</template>

<script lang="ts">
import { defineComponent } from 'vue'

import { doAssign, getByIdForAssign } from '@/api/sysMenu'
import DataCard from '@/components/DataCard.vue'
import PageHeader from '@/components/PageHeader.vue'
import {
  assignMenuLabel,
  collectCheckedIds,
  mergeAssignMenuIds,
  presentAssignableConfigMenus,
} from '@/config/sys-menu'
import { sysRolePath } from '@/router/paths'
import { useUserStore } from '@/store/modules/user'
import type { EntityId, MenuNode } from '@/types/domain'

interface MenuTreeInstance {
  setCheckedKeys(keys: EntityId[]): void
  getCheckedNodes(leafOnly?: boolean, includeHalfChecked?: boolean): MenuNode[]
}

function queryValue(value: string | null | Array<string | null> | undefined): string {
  return Array.isArray(value) ? value[0] || '' : value || ''
}

export default defineComponent({
  name: 'AssignAuth',
  components: { DataCard, PageHeader },
  data() {
    return {
      saving: false,
      fullTree: [] as MenuNode[],
      menuTree: [] as MenuNode[],
      treeProps: {
        children: 'children',
        label: (node: MenuNode) => assignMenuLabel(node),
      },
    }
  },
  computed: {
    roleName() {
      return queryValue(this.$route.query.roleName)
    },
  },
  created() {
    this.fetchTree()
  },
  methods: {
    sysRolePath,
    fetchTree() {
      const roleId = queryValue(this.$route.query.id)
      if (!roleId) return
      getByIdForAssign(roleId).then((response) => {
        this.fullTree = response.data || []
        this.menuTree = presentAssignableConfigMenus(this.fullTree)
        this.$nextTick(() => {
          const tree = this.$refs.tree as unknown as MenuTreeInstance | undefined
          tree?.setCheckedKeys(collectCheckedIds(this.menuTree))
        })
      })
    },
    save() {
      const roleId = queryValue(this.$route.query.id)
      const tree = this.$refs.tree as unknown as MenuTreeInstance | undefined
      if (!roleId || !tree) return
      const checkedNodes = tree.getCheckedNodes(false, true)
      const checkedIds = checkedNodes.flatMap((node) => (node.id == null ? [] : [node.id]))
      const menuIdList = mergeAssignMenuIds(checkedIds)
      this.saving = true
      doAssign(roleId, menuIdList)
        .then((response) => {
          this.$message.success(response.message || '保存成功')
          return useUserStore().recognition?.resume(sysRolePath())
        })
        .catch(() => {})
        .finally(() => {
          this.saving = false
        })
    },
  },
})
</script>

<style lang="scss" scoped>
.role-name {
  font-size: 13px;
}

.actions {
  display: flex;
  align-items: center;
  gap: 8px;
}
</style>
