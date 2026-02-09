import { Button, Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui';

export default function Page() {
  return (
    <main className="grid gap-6 md:grid-cols-2">
      <Card>
        <CardHeader>
          <CardTitle>下一步</CardTitle>
          <CardDescription>
            先启动后端，然后用 ingest 上报几条事件，系统会自动发现 API。接着创建监控订阅（preview/confirm），自动生成策略（policies）。最后打开
            Alerts/Notifications，让系统“持续工作起来”。
          </CardDescription>
        </CardHeader>
        <CardContent>
          <div className="flex flex-wrap gap-2">
            <Button asChild>
              <a href="/subscriptions">创建订阅</a>
            </Button>
            <Button asChild variant="secondary">
              <a href="/apis">查看 API</a>
            </Button>
            <Button asChild variant="secondary">
              <a href="/synthetic-monitor">合成探测</a>
            </Button>
            <Button asChild variant="secondary">
              <a href="/alerts">查看告警</a>
            </Button>
            <Button asChild variant="secondary">
              <a href="/notifications">配置通知</a>
            </Button>
          </div>
        </CardContent>
      </Card>

      <Card className="md:col-span-2">
        <CardHeader>
          <CardTitle>绿色运行方式</CardTitle>
          <CardDescription>
            后端：运行根目录 run.ps1（可自动下载 JDK17 + Maven）。前端：运行根目录 dev-frontend.ps1（可自动下载 Node + pnpm）。
          </CardDescription>
        </CardHeader>
      </Card>
    </main>
  );
}
