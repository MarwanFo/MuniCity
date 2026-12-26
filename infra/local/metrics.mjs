import { createServer } from 'node:http';

// Ne publier que les compteurs des files et les mesures WildFly sur le réseau interne.
const queues = 'org.apache.activemq.artemis:broker=*,component=addresses,address=*,subcomponent=queues,routing-type=*,queue=*';
const authorization = 'Basic ' + Buffer.from('municity-broker:' + process.env.ARTEMIS_PASSWORD).toString('base64');
async function queueDepths() {
  const response = await fetch('http://artemis:8161/console/jolokia/read/' + queues + '/MessageCount', {
    headers: { authorization, origin: 'http://localhost:8161' },
    signal: AbortSignal.timeout(4000)
  });
  const result = await response.json();
  if (!response.ok || result.status !== 200) throw new Error('Jolokia indisponible');
  const lines = ['# TYPE artemis_message_count gauge'];
  for (const [bean, fields] of Object.entries(result.value)) {
    const queue = bean.match(/,queue="([^"]+)"/)?.[1];
    if (queue && Number.isFinite(fields.MessageCount)) {
      lines.push('artemis_message_count{queue=' + JSON.stringify(queue) + '} ' + fields.MessageCount);
    }
  }
  return lines.join('\n') + '\n';
}
createServer(async (req, res) => {
  res.setHeader('Content-Type', 'text/plain; version=0.0.4');
  try {
    if (req.url === '/artemis') return res.end(await queueDepths());
    if (req.url !== '/metrics') return res.writeHead(404).end();
    const data = await fetch('http://127.0.0.1:9990/metrics', {signal: AbortSignal.timeout(4000)});
    res.writeHead(data.status).end(await data.text());
  } catch {
    res.writeHead(503).end();
  }
}).listen(9110);
