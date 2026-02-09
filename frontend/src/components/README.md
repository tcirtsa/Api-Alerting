# UI Component Library

这是为 API Alerting 前端构建的可复用 React 组件库。所有组件都基于现有的全局 CSS 变量系统，确保设计一致性。

## 快速开始

### 导入组件

```typescript
import { Button, Card, Input, Alert, Table } from '@/components/ui';
```

## 组件列表

### 布局组件 (Layout)

#### Stack
垂直列表布局容器。

```typescript
import { Stack } from '@/components/ui';

<Stack>
  <div>Item 1</div>
  <div>Item 2</div>
</Stack>
```

#### Grid
自适应网格布局。

```typescript
import { Grid } from '@/components/ui';

<Grid>
  <div>Col 1</div>
  <div>Col 2</div>
  <div>Col 3</div>
</Grid>
```

#### FormGrid
两列表单网格（响应式）。

```typescript
import { FormGrid } from '@/components/ui';

<FormGrid>
  <Input label="First Name" />
  <Input label="Last Name" />
</FormGrid>
```

#### PageHeader
页面标题区域，支持标题、副标题和操作按钮。

```typescript
import { PageHeader, Button } from '@/components/ui';

<PageHeader
  title="告警管理"
  subtitle="查看和管理所有告警"
  actions={
    <>
      <Button>刷新</Button>
      <Button variant="primary">新建</Button>
    </>
  }
/>
```

#### Container
固定宽度容器。

```typescript
import { Container } from '@/components/ui';

<Container>
  <p>Page content</p>
</Container>
```

---

### 卡片组件 (Card)

#### Card
基础卡片容器。

```typescript
import { Card, CardHeader, CardTitle, CardMeta } from '@/components/ui';

<Card>
  <CardHeader>
    <CardTitle>卡片标题</CardTitle>
    <CardMeta>
      <span>2024-01-15</span>
      <span>作者：张三</span>
    </CardMeta>
  </CardHeader>
  <p>卡片内容</p>
</Card>
```

**变体：**
- `default` - 白色背景，有阴影
- `soft` - 浅灰背景，无阴影

```typescript
<Card variant="soft">
  <p>Soft card content</p>
</Card>
```

---

### 按钮组件 (Button)

#### Button
可复用按钮，支持多种变体。

```typescript
import { Button } from '@/components/ui';

<Button>Default</Button>
<Button variant="primary">Primary</Button>
<Button variant="danger">Delete</Button>
<Button disabled>Disabled</Button>
```

**属性：**
- `variant`: `'default' | 'primary' | 'danger'` (默认: `'default'`)
- `size`: `'sm' | 'md' | 'lg'` (默认: `'md'`)
- 其他 HTML button 属性

---

### 表单组件 (Form)

#### FormField
表单字段容器，包含标签、输入框、提示和错误信息。

```typescript
import { FormField, Input } from '@/components/ui';

<FormField label="Email" hint="Enter your email address">
  <input type="email" />
</FormField>

<FormField label="Password" error="Password is required">
  <input type="password" />
</FormField>
```

#### Input
输入框组件。

```typescript
import { Input } from '@/components/ui';

<Input placeholder="输入..." />
<Input label="Full Name" hint="Enter your full name" />
<Input label="Email" error="Invalid email" value="test" />
```

#### Select
下拉选择框。

```typescript
import { Select } from '@/components/ui';

<Select label="Status">
  <option value="">Select...</option>
  <option value="active">Active</option>
  <option value="inactive">Inactive</option>
</Select>

// 或使用 options 数组
<Select
  label="Priority"
  options={[
    { value: 'low', label: 'Low' },
    { value: 'high', label: 'High' }
  ]}
/>
```

#### TextArea
多行文本输入框。

```typescript
import { TextArea } from '@/components/ui';

<TextArea label="Description" placeholder="Enter description..." rows={4} />
```

#### Checkbox
复选框。

```typescript
import { Checkbox } from '@/components/ui';

<Checkbox label="I agree to terms" />
<Checkbox label="Remember me" defaultChecked />
```

---

### 徽章和标签组件 (Badge & Tag)

#### Badge
用于显示状态或标记的小徽章。

```typescript
import { Badge } from '@/components/ui';

<Badge>Default</Badge>
<Badge variant="green">Success</Badge>
<Badge variant="orange">Warning</Badge>
<Badge variant="red">Error</Badge>
```

#### Tag & TagList
用于显示多个标签列表。

```typescript
import { Tag, TagList } from '@/components/ui';

<TagList>
  <Tag>JavaScript</Tag>
  <Tag>React</Tag>
  <Tag>TypeScript</Tag>
</TagList>
```

---

### 警告/提示组件 (Alert)

#### Alert
显示消息提示（错误、成功、信息、警告）。

```typescript
import { Alert } from '@/components/ui';
import { useState } from 'react';

function MyComponent() {
  const [message, setMessage] = useState<string | null>(null);

  return (
    <>
      <Alert
        variant="error"
        message={message}
        onDismiss={() => setMessage(null)}
      />
      <button onClick={() => setMessage('Something went wrong!')}>
        Show Error
      </button>
    </>
  );
}
```

**属性：**
- `variant`: `'error' | 'success' | 'info' | 'warning'`
- `message`: 显示的消息内容（`null` 时不显示）
- `onDismiss`: 关闭回调
- `autoDismissMs`: 自动关闭时间（毫秒，success 默认 4000）

---

### 表格组件 (Table)

#### Table & 相关组件
创建结构化表格。

```typescript
import { TableWrapper, Table, TableHead, TableBody, TableRow, TableHeaderCell, TableCell } from '@/components/ui';

<TableWrapper>
  <Table>
    <TableHead>
      <TableRow>
        <TableHeaderCell>Name</TableHeaderCell>
        <TableHeaderCell>Email</TableHeaderCell>
        <TableHeaderCell>Status</TableHeaderCell>
      </TableRow>
    </TableHead>
    <TableBody>
      <TableRow>
        <TableCell>张三</TableCell>
        <TableCell>zhangsan@example.com</TableCell>
        <TableCell>Active</TableCell>
      </TableRow>
    </TableBody>
  </Table>
</TableWrapper>
```

#### TableEmpty
表格空状态。

```typescript
<TableEmpty message="No data available" />
```

---

### 模态对话框 (Modal)

#### Modal
模态对话框组件。

```typescript
import { Modal, Button } from '@/components/ui';
import { useState } from 'react';

function MyComponent() {
  const [isOpen, setIsOpen] = useState(false);

  return (
    <>
      <Button onClick={() => setIsOpen(true)}>Open Modal</Button>
      
      <Modal
        isOpen={isOpen}
        onClose={() => setIsOpen(false)}
        title="确认删除"
        footer={
          <>
            <Button onClick={() => setIsOpen(false)}>取消</Button>
            <Button variant="danger">删除</Button>
          </>
        }
      >
        <p>确定要删除这条记录吗？此操作无法撤销。</p>
      </Modal>
    </>
  );
}
```

**属性：**
- `isOpen`: 是否显示
- `onClose`: 关闭回调
- `title`: 模态框标题
- `closeButton`: 是否显示关闭按钮（默认: true）
- `footer`: 底部操作区

---

### 其他组件 (Misc)

#### Text
文本容器，支持多种变体。

```typescript
import { Text } from '@/components/ui';

<Text>Normal text</Text>
<Text variant="muted">Muted text</Text>
<Text variant="code">Code text</Text>
```

#### CodeBlock
代码块展示。

```typescript
import { CodeBlock } from '@/components/ui';

<CodeBlock>
  {`const greeting = 'Hello, World!';
console.log(greeting);`}
</CodeBlock>

// 限制高度
<CodeBlock clamp>
  {longCodeString}
</CodeBlock>
```

#### DetailsBox
展开/折叠详情框。

```typescript
import { DetailsBox } from '@/components/ui';

<DetailsBox summary="点击展开更多信息">
  <p>这是详情内容</p>
  <p>可以包含任何 React 元素</p>
</DetailsBox>
```

#### Loading
加载状态提示。

```typescript
import { Loading } from '@/components/ui';

<Loading message="数据加载中..." />
```

#### EmptyState
空状态提示。

```typescript
import { EmptyState, Button } from '@/components/ui';

<EmptyState
  title="暂无数据"
  description="您还没有创建任何告警规则"
  action={<Button variant="primary">创建规则</Button>}
/>
```

#### Separator
分隔线。

```typescript
import { Separator } from '@/components/ui';

<div>
  <p>Section 1</p>
  <Separator />
  <p>Section 2</p>
</div>
```

---

## 完整示例

以下是如何使用这些组件构建一个完整的告警页面：

```typescript
'use client';

import {
  Stack,
  Card,
  PageHeader,
  Button,
  FormGrid,
  Input,
  Select,
  Checkbox,
  Alert,
  TableWrapper,
  Table,
  TableHead,
  TableBody,
  TableRow,
  TableHeaderCell,
  TableCell,
  Badge,
} from '@/components/ui';
import { useState } from 'react';

export default function AlertsPage() {
  const [error, setError] = useState<string | null>(null);
  const [success, setSuccess] = useState<string | null>(null);
  const [status, setStatus] = useState('');

  return (
    <Stack>
      <Card>
        <PageHeader
          title="告警管理"
          subtitle="查看和管理所有告警规则"
          actions={
            <>
              <Button>刷新</Button>
              <Button variant="primary">新建告警</Button>
            </>
          }
        />

        <Alert
          variant="error"
          message={error}
          onDismiss={() => setError(null)}
        />
        <Alert
          variant="success"
          message={success}
          onDismiss={() => setSuccess(null)}
        />

        <FormGrid style={{ marginTop: 12 }}>
          <Input
            label="搜索"
            placeholder="告警名称..."
          />
          <Select
            label="状态"
            value={status}
            onChange={(e) => setStatus(e.target.value)}
          >
            <option value="">全部</option>
            <option value="active">启用</option>
            <option value="inactive">禁用</option>
          </Select>
        </FormGrid>

        <TableWrapper style={{ marginTop: 12 }}>
          <Table>
            <TableHead>
              <TableRow>
                <TableHeaderCell>名称</TableHeaderCell>
                <TableHeaderCell>状态</TableHeaderCell>
                <TableHeaderCell>触发次数</TableHeaderCell>
                <TableHeaderCell>操作</TableHeaderCell>
              </TableRow>
            </TableHead>
            <TableBody>
              <TableRow>
                <TableCell>高错误率告警</TableCell>
                <TableCell>
                  <Badge variant="green">启用</Badge>
                </TableCell>
                <TableCell>5 次</TableCell>
                <TableCell>
                  <Button size="sm">编辑</Button>
                  <Button size="sm" variant="danger">删除</Button>
                </TableCell>
              </TableRow>
            </TableBody>
          </Table>
        </TableWrapper>
      </Card>
    </Stack>
  );
}
```

---

## 设计原则

1. **无依赖** - 所有组件仅使用 React 和现有 CSS，无第三方 UI 库依赖
2. **一致性** - 所有样式基于全局 CSS 变量（颜色、间距、圆角等）
3. **灵活性** - 支持 `className` 和其他 HTML 属性进行自定义
4. **可访问性** - 包含必要的 ARIA 属性和语义 HTML

## 定制样式

如需覆盖组件样式，可以：

1. **传递 className**
   ```typescript
   <Button className="my-custom-style">Click me</Button>
   ```

2. **修改全局 CSS 变量** (在 `globals.css`)
   ```css
   :root {
     --primary: #your-color;
     --radius: 12px;
   }
   ```

3. **内联样式**
   ```typescript
   <Card style={{ padding: '24px' }}>...</Card>
   ```
