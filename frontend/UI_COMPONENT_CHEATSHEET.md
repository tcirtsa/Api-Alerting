# UI 组件库快速参考

## 导入所有组件

```typescript
import {
  // 布局
  Stack, Grid, FormGrid, PageHeader, Container,
  // 卡片
  Card, CardHeader, CardTitle, CardMeta,
  // 按钮
  Button,
  // 表单
  FormField, Input, Select, TextArea, Checkbox,
  // 徽章标签
  Badge, Tag, TagList,
  // 警告提示
  Alert,
  // 表格
  Table, TableHead, TableBody, TableRow, TableHeaderCell, TableCell, TableWrapper, TableEmpty,
  // 模态框
  Modal,
  // 其他
  Text, CodeBlock, DetailsBox, Loading, EmptyState, Separator,
} from '@/components/ui';
```

## 最常用组件

### Stack - 垂直布局
```typescript
<Stack>
  <div>Item 1</div>
  <div>Item 2</div>
</Stack>
```

### Card - 卡片容器
```typescript
<Card>
  <p>内容</p>
</Card>

<Card variant="soft">
  <p>浅色卡片</p>
</Card>
```

### Button - 按钮
```typescript
<Button>默认</Button>
<Button variant="primary">主要</Button>
<Button variant="danger">危险</Button>
<Button disabled>禁用</Button>
```

### PageHeader - 页面标题
```typescript
<PageHeader
  title="页面标题"
  subtitle="副标题"
  actions={
    <>
      <Button>刷新</Button>
      <Button variant="primary">创建</Button>
    </>
  }
/>
```

### Alert - 提示消息
```typescript
<Alert variant="error" message={error} onDismiss={() => setError(null)} />
<Alert variant="success" message="成功！" />
<Alert variant="info" message="提示信息" />
<Alert variant="warning" message="警告" />
```

### FormGrid + Input/Select - 表单
```typescript
<FormGrid>
  <Input label="名称" placeholder="输入..." />
  <Select label="状态">
    <option value="">选择</option>
    <option value="1">选项1</option>
  </Select>
  <TextArea label="描述" rows={3} />
  <Checkbox label="我同意条款" />
</FormGrid>
```

### Table - 表格
```typescript
<TableWrapper>
  <Table>
    <TableHead>
      <TableRow>
        <TableHeaderCell>列1</TableHeaderCell>
        <TableHeaderCell>列2</TableHeaderCell>
      </TableRow>
    </TableHead>
    <TableBody>
      {items.map((item) => (
        <TableRow key={item.id}>
          <TableCell>{item.name}</TableCell>
          <TableCell>{item.value}</TableCell>
        </TableRow>
      ))}
    </TableBody>
  </Table>
</TableWrapper>
```

### Badge - 徽章
```typescript
<Badge>默认</Badge>
<Badge variant="green">成功</Badge>
<Badge variant="orange">警告</Badge>
<Badge variant="red">错误</Badge>
```

### Modal - 模态框
```typescript
const [isOpen, setIsOpen] = useState(false);

<Modal
  isOpen={isOpen}
  onClose={() => setIsOpen(false)}
  title="对话框标题"
  footer={
    <>
      <Button onClick={() => setIsOpen(false)}>取消</Button>
      <Button variant="primary">确认</Button>
    </>
  }
>
  <p>对话框内容</p>
</Modal>
```

### EmptyState - 空状态
```typescript
{items.length === 0 && (
  <EmptyState
    title="暂无数据"
    description="还没有创建任何数据"
    action={<Button variant="primary">创建</Button>}
  />
)}
```

## 完整页面模板

```typescript
'use client';

import { useState } from 'react';
import {
  Stack, Card, PageHeader, Button,
  FormGrid, Input, Select, Alert,
  TableWrapper, Table, TableHead, TableBody, TableRow, TableHeaderCell, TableCell,
  Badge, EmptyState, Modal,
} from '@/components/ui';

type Item = {
  id: number;
  name: string;
  status: string;
};

export default function MyPage() {
  const [items, setItems] = useState<Item[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [success, setSuccess] = useState<string | null>(null);
  const [isModalOpen, setIsModalOpen] = useState(false);
  const [statusFilter, setStatusFilter] = useState('');

  const handleRefresh = async () => {
    setLoading(true);
    try {
      // 加载数据
      setSuccess('刷新成功');
    } catch (err) {
      setError((err as Error).message);
    } finally {
      setLoading(false);
    }
  };

  return (
    <Stack>
      <Card>
        <PageHeader
          title="标题"
          subtitle="描述"
          actions={
            <>
              <Button onClick={handleRefresh} disabled={loading}>
                刷新
              </Button>
              <Button variant="primary" onClick={() => setIsModalOpen(true)}>
                新增
              </Button>
            </>
          }
        />

        <Alert variant="error" message={error} onDismiss={() => setError(null)} />
        <Alert variant="success" message={success} onDismiss={() => setSuccess(null)} />

        <FormGrid style={{ marginTop: 12 }}>
          <Input label="搜索" placeholder="输入..." />
          <Select
            label="状态"
            value={statusFilter}
            onChange={(e) => setStatusFilter(e.target.value)}
          >
            <option value="">全部</option>
            <option value="active">启用</option>
            <option value="inactive">禁用</option>
          </Select>
        </FormGrid>

        {items.length === 0 ? (
          <EmptyState
            title="暂无数据"
            description="还没有添加任何项目"
            action={<Button variant="primary">新增</Button>}
          />
        ) : (
          <TableWrapper style={{ marginTop: 12 }}>
            <Table>
              <TableHead>
                <TableRow>
                  <TableHeaderCell>名称</TableHeaderCell>
                  <TableHeaderCell>状态</TableHeaderCell>
                  <TableHeaderCell>操作</TableHeaderCell>
                </TableRow>
              </TableHead>
              <TableBody>
                {items.map((item) => (
                  <TableRow key={item.id}>
                    <TableCell>{item.name}</TableCell>
                    <TableCell>
                      <Badge variant={item.status === 'active' ? 'green' : 'orange'}>
                        {item.status}
                      </Badge>
                    </TableCell>
                    <TableCell>
                      <Button>编辑</Button>
                      <Button variant="danger">删除</Button>
                    </TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          </TableWrapper>
        )}
      </Card>

      <Modal
        isOpen={isModalOpen}
        onClose={() => setIsModalOpen(false)}
        title="新增项目"
        footer={
          <>
            <Button onClick={() => setIsModalOpen(false)}>取消</Button>
            <Button variant="primary">保存</Button>
          </>
        }
      >
        <FormGrid>
          <Input label="名称" placeholder="输入名称..." />
          <Select label="状态">
            <option value="active">启用</option>
            <option value="inactive">禁用</option>
          </Select>
        </FormGrid>
      </Modal>
    </Stack>
  );
}
```

## 快速技巧

### 条件渲染 Alert
```typescript
{error && <Alert variant="error" message={error} onDismiss={() => setError(null)} />}
{loading && <Alert variant="info" message="加载中..." onDismiss={() => {}} />}
```

### 自定义样式
```typescript
<Button style={{ marginTop: 12 }} className="my-custom-class">
  Click
</Button>
```

### 表单验证
```typescript
const [email, setEmail] = useState('');
const [emailError, setEmailError] = useState('');

<Input
  label="邮箱"
  value={email}
  onChange={(e) => setEmail(e.target.value)}
  error={emailError}
/>
```

### 加载状态
```typescript
{loading ? (
  <Loading message="加载中..." />
) : (
  <TableWrapper>...</TableWrapper>
)}
```

### 禁用状态
```typescript
<Button disabled={loading}>
  {loading ? '处理中...' : '保存'}
</Button>
```

## 样式系统

所有颜色、间距、圆角都来自 CSS 变量（`globals.css`）：

```css
--primary: #4f46e5        /* 主色 */
--danger: #dc2626         /* 危险色 */
--success: #16a34a        /* 成功色 */
--warning: #d97706        /* 警告色 */
--muted: #64748b          /* 灰色文本 */
--border: #e2e8f0         /* 边框色 */
--radius: 14px            /* 圆角 */
```

要修改全局样式，编辑 `src/app/globals.css` 中的 `:root` 变量。

## 组件文件位置

- 所有 UI 组件：`src/components/ui/`
- 组件导出：`src/components/ui/index.ts`
- 文档：`src/components/README.md`

## 下一步

1. 在现有页面中使用这些组件
2. 逐步替换内联样式和手写 HTML
3. 参考 `REFACTOR_EXAMPLE.md` 了解改造方案
4. 遇到问题？查看 `src/components/README.md` 的完整文档