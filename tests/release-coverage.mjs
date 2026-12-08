import { spawnSync } from 'node:child_process';
import { existsSync, mkdirSync, mkdtempSync, readFileSync, readdirSync, rmSync, writeFileSync } from 'node:fs';
import { join, relative } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = fileURLToPath(new URL('../', import.meta.url));
const dir = join(root, 'target', 'release-coverage');
const agent = join(dir, 'agent.jar');
const overlay = join(dir, 'compose.json');
const dataFile = '/tmp/aureon-release.exec';
const services = ['orchestrator', 'paperpilot', 'scamshield', 'lifebridge', 'accessai'];
const compose = ['compose', '-f', 'docker-compose.yml', '-f', relative(root, overlay)];

function run(command, args, cwd = root) {
  const result = spawnSync(command, args, { cwd, stdio: 'inherit' });
  if (result.error) throw result.error;
  if (result.status !== 0) throw new Error(`${command} ${args[0]} exited with ${result.status ?? result.signal}`);
}

if (!existsSync(agent) || !existsSync(join(dir, 'cli.jar'))) {
  throw new Error('Run the Maven Wrapper with -N -Prelease-coverage validate first.');
}

if (process.argv[2] === 'prepare') {
  writeFileSync(overlay, JSON.stringify({ services: Object.fromEntries(services.map(service => [service, {
    environment: { JAVA_TOOL_OPTIONS: `-Xmx192m -XX:ActiveProcessorCount=2 -javaagent:/coverage/agent.jar=destfile=${dataFile},includes=ai.aureon.*` },
    volumes: [{ type: 'bind', source: './target/release-coverage/agent.jar', target: '/coverage/agent.jar', read_only: true }],
  }])) }, null, 2) + '\n');
} else if (process.argv[2] === 'report') {
  const output = mkdtempSync(join(dir, 'report-'));
  const runtime = command => process.env.JAVA_HOME ? join(process.env.JAVA_HOME, 'bin', command) : command;
  const report = ['-jar', join(dir, 'cli.jar'), 'report'];
  const inputs = [];
  const args = [];
  run('docker', [...compose, 'stop', ...services]);
  for (const service of services) {
    const folder = join(output, service);
    mkdirSync(folder);
    const exec = join(folder, 'aureon.exec');
    const jar = join(folder, 'app.jar');
    run('docker', [...compose, 'cp', `${service}:${dataFile}`, exec]);
    run('docker', [...compose, 'cp', `${service}:/app/app.jar`, jar]);
    run(runtime('jar'), ['xf', jar, 'BOOT-INF/classes/ai/aureon/'], folder);
    const classes = join(folder, 'BOOT-INF', 'classes');
    for (const entry of readdirSync(classes, { recursive: true })) {
      if (/(?:Application|Security)\.class$/.test(entry)) rmSync(join(classes, entry));
    }
    inputs.push(exec);
    args.push('--classfiles', classes, '--sourcefiles', join(root, service === 'orchestrator' ? service : `services/${service}`, 'src', 'main', 'java'));
  }
  const csv = join(output, 'coverage.csv');
  run(runtime('java'), [...report, ...inputs, ...args, '--name', 'AUREON AI business services', '--html', join(output, 'html'), '--csv', csv]);
  const totals = { LINE: [0, 0], BRANCH: [0, 0] };
  const [header, ...rows] = readFileSync(csv, 'utf8').trim().split(/\r?\n/).map(line => line.split(','));
  for (const row of rows) {
    for (const [kind, counts] of Object.entries(totals)) {
      counts[0] += Number(row[header.indexOf(`${kind}_COVERED`)]);
      counts[1] += Number(row[header.indexOf(`${kind}_MISSED`)]);
    }
  }
  const coverage = Object.fromEntries(Object.entries(totals).map(([kind, [covered, missed]]) => [kind.toLowerCase(), {
    covered, total: covered + missed, percent: Number((100 * covered / (covered + missed)).toFixed(2)),
  }]));
  const summary = { coverage, report: relative(root, join(output, 'html', 'index.html')) };
  writeFileSync(join(dir, 'summary.json'), JSON.stringify(summary, null, 2) + '\n');
  console.log(JSON.stringify(summary, null, 2));
  if (!(totals.LINE[0] / (totals.LINE[0] + totals.LINE[1]) >= 0.8)) {
    throw new Error('Backend business-service line coverage fell below 80%.');
  }
} else {
  throw new Error('Use prepare or report.');
}
