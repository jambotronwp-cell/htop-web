import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';

import { Dashboard, buildTree } from './dashboard';
import { SystemMetricsService } from '../core/services/system-metrics.service';
import { SystemProcess } from '../core/models/system-process.model';

function proc(pid: number, parentPid: number, extra: Partial<SystemProcess> = {}): SystemProcess {
  return {
    pid,
    parentPid,
    name: `p${pid}`,
    state: 'S',
    cpuUsagePercent: 0,
    residentMemoryBytes: 0,
    virtualMemoryBytes: 0,
    uptimeSeconds: 0,
    threadCount: 1,
    user: 'root',
    command: `cmd${pid}`,
    priority: 20,
    nice: 0,
    sharedMemoryBytes: 0,
    ioReadBytesPerSecond: 0,
    ioWriteBytesPerSecond: 0,
    ...extra,
  };
}

describe('Dashboard (htop view)', () => {
  let dashboard: Dashboard;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        {
          provide: SystemMetricsService,
          useValue: {
            metrics$: of(null),
            processes$: of([]),
            linux$: of(null),
            cpu$: of(null),
            memory$: of(null),
            disks$: of([]),
            network$: of([]),
          },
        },
      ],
    });
    dashboard = TestBed.runInInjectionContext(() => new Dashboard());
    dashboard.setViewMode('htop');
  });

  it('has only keys that work: no Kill, Nice or Setup', () => {
    const labels = dashboard.functionKeys.map((key) => key.label);
    expect(labels).toEqual(['Help', 'Search', 'Filter', 'Tree', 'SortBy', 'Quit']);
  });

  it('F6 goes through the sort columns', () => {
    expect(dashboard.processSort).toBe('cpu');
    dashboard.handleFunctionKey('F6');
    expect(dashboard.processSort).toBe('memory');
    dashboard.handleFunctionKey('F6');
    dashboard.handleFunctionKey('F6');
    dashboard.handleFunctionKey('F6');
    expect(dashboard.processSort).toBe('name');
    dashboard.handleFunctionKey('F6');
    expect(dashboard.processSort).toBe('cpu');
  });

  it('F5 draws the tree, F10 goes back to Monitor, F1 opens help', () => {
    dashboard.handleFunctionKey('F5');
    expect(dashboard.treeView).toBe(true);
    dashboard.handleFunctionKey('F1');
    expect(dashboard.helpOpen).toBe(true);
    dashboard.handleFunctionKey('F10');
    expect(dashboard.viewMode).toBe('monitor');
    expect(dashboard.helpOpen).toBe(false);
  });

  it('filter hides, search only moves the selection', () => {
    const processes = [proc(1, 0, { command: 'init' }), proc(2, 1, { command: 'nginx' }), proc(3, 1, { command: 'java' })];
    dashboard.processSort = 'pid';
    dashboard.sortDescending = false;

    dashboard.processFilter = 'nginx';
    expect(dashboard.getRows(processes).map((row) => row.process.pid)).toEqual([2]);

    dashboard.processFilter = '';
    dashboard.searchQuery = 'java';
    dashboard.findNext(processes, 0);
    expect(dashboard.getRows(processes)).toHaveLength(3);
    expect(dashboard.selectedPid).toBe(3);

    // the list re-sorts (CPU changed): the selection stays on the same process
    dashboard.processSort = 'cpu';
    dashboard.sortDescending = true;
    const resorted = [proc(1, 0, { command: 'init' }), proc(2, 1, { command: 'nginx', cpuUsagePercent: 50 }), proc(3, 1, { command: 'java' })];
    const rows = dashboard.getRows(resorted);
    expect(rows.findIndex((row, index) => dashboard.isSelected(row, index))).toBe(rows.findIndex((row) => row.process.pid === 3));
  });

  it('I/O: busiest first, unreadable (N/A) last', () => {
    const processes = [
      proc(1, 0, { ioReadBytesPerSecond: null, ioWriteBytesPerSecond: null }),
      proc(2, 0, { ioReadBytesPerSecond: 10, ioWriteBytesPerSecond: 0 }),
      proc(3, 0, { ioReadBytesPerSecond: 0, ioWriteBytesPerSecond: 5000 }),
    ];
    expect(dashboard.getIoProcesses(processes).map((p) => p.pid)).toEqual([3, 2, 1]);
    expect(dashboard.formatRate(null)).toBe('N/A');
  });
});

describe('buildTree', () => {
  it('puts children under their parent with branches', () => {
    const rows = buildTree([proc(1, 0), proc(2, 1), proc(3, 2), proc(4, 1)]);
    expect(rows.map((row) => row.process.pid)).toEqual([1, 2, 3, 4]);
    expect(rows.map((row) => row.prefix)).toEqual(['', '├─ ', '│  └─ ', '└─ ']);
  });

  it('a process whose parent is not listed is a root', () => {
    const rows = buildTree([proc(10, 999), proc(11, 10)]);
    expect(rows.map((row) => row.prefix)).toEqual(['', '└─ ']);
  });
});
