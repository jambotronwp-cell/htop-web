import { AsyncPipe, DecimalPipe } from '@angular/common';
import { Component, HostListener, inject } from '@angular/core';

import { SystemMetricsService } from '../core/services/system-metrics.service';
import { SystemProcess } from '../core/models/system-process.model';

export type ProcessSort = 'cpu' | 'memory' | 'pid' | 'time' | 'name';
type DashboardView = 'monitor' | 'htop';
type HtopTab = 'main' | 'io';
type InputMode = 'filter' | 'search';

/** A row of the process list: in the tree (F5) with the branch drawn before the command */
export interface ProcessRow {
  process: SystemProcess;
  prefix: string;
}

/** F6 goes through these in turn */
export const SORT_ORDER: ProcessSort[] = ['cpu', 'memory', 'pid', 'time', 'name'];

const SORT_LABELS: Record<ProcessSort, string> = {
  cpu: 'CPU%',
  memory: 'MEM%',
  pid: 'PID',
  time: 'TIME+',
  name: 'Command',
};

/**
 * Owner 2026-12-04: two views (Monitor and htop), only keys that do something. htop-web only reads: there is no
 * Kill, Nice or Setup — the server cannot stop or change a process, and the page does not pretend it can.
 */
@Component({
  selector: 'app-dashboard',
  standalone: true,
  imports: [AsyncPipe, DecimalPipe],
  templateUrl: './dashboard.html',
  styleUrl: './dashboard.scss',
})
export class Dashboard {
  private readonly _systemMetricsService = inject(SystemMetricsService);

  readonly metrics$ = this._systemMetricsService.metrics$;
  readonly processes$ = this._systemMetricsService.processes$;
  readonly linux$ = this._systemMetricsService.linux$;
  readonly cpu$ = this._systemMetricsService.cpu$;
  readonly memory$ = this._systemMetricsService.memory$;
  readonly disks$ = this._systemMetricsService.disks$;
  readonly network$ = this._systemMetricsService.network$;

  readonly meterSegments20 = Array.from({ length: 20 }, (_, index) => index);
  readonly meterSegments35 = Array.from({ length: 35 }, (_, index) => index);
  readonly meterSegments15 = Array.from({ length: 15 }, (_, index) => index);

  readonly functionKeys = [
    { key: 'F1', label: 'Help' },
    { key: 'F3', label: 'Search' },
    { key: 'F4', label: 'Filter' },
    { key: 'F5', label: 'Tree' },
    { key: 'F6', label: 'SortBy' },
    { key: 'F10', label: 'Quit' },
  ];

  viewMode: DashboardView = 'monitor';
  htopTab: HtopTab = 'main';

  inputMode: InputMode = 'filter';
  processFilter = '';
  searchQuery = '';
  processSort: ProcessSort = 'cpu';
  sortDescending = true;
  treeView = false;
  helpOpen = false;
  /** The selection follows the process, not the row: the list re-sorts every refresh (htop does the same) */
  selectedPid: number | null = null;
  private _lastRows: ProcessRow[] = [];

  setViewMode(mode: DashboardView): void {
    this.viewMode = mode;
    this.helpOpen = false;
  }

  setHtopTab(tab: HtopTab): void {
    this.htopTab = tab;
  }

  get sortLabel(): string {
    return SORT_LABELS[this.processSort];
  }

  /** The list as shown: filtered (F4), sorted (F6 / column), in the tree (F5) if on */
  getRows(processes: SystemProcess[]): ProcessRow[] {
    const query = this.processFilter.trim().toLowerCase();
    const visible = query
      ? processes.filter((process) => matches(process, query))
      : processes;
    const sorted = [...visible].sort((a, b) => this.compare(a, b));

    const rows = this.treeView ? buildTree(sorted) : sorted.map((process) => ({ process, prefix: '' }));
    this._lastRows = rows;
    return rows;
  }

  /** I/O tab: who reads and writes the disk most; processes of other users (null) last */
  getIoProcesses(processes: SystemProcess[]): SystemProcess[] {
    const total = (process: SystemProcess) =>
      process.ioReadBytesPerSecond === null || process.ioWriteBytesPerSecond === null
        ? -1
        : process.ioReadBytesPerSecond + process.ioWriteBytesPerSecond;
    return [...processes].sort((a, b) => total(b) - total(a) || a.pid - b.pid);
  }

  sortBy(column: ProcessSort): void {
    if (this.processSort === column) {
      this.sortDescending = !this.sortDescending;
    } else {
      this.processSort = column;
      this.sortDescending = column !== 'pid' && column !== 'name';
    }
  }

  /** F6: the next sort column */
  nextSort(): void {
    const next = SORT_ORDER[(SORT_ORDER.indexOf(this.processSort) + 1) % SORT_ORDER.length];
    this.processSort = next;
    this.sortDescending = next !== 'pid' && next !== 'name';
  }

  toggleTree(): void {
    this.treeView = !this.treeView;
  }

  countRunningProcesses(processes: SystemProcess[]): number {
    return processes.filter((process) => process.state === 'R').length;
  }

  countThreads(processes: SystemProcess[]): number {
    return processes.reduce((sum, process) => sum + (process.threadCount || 0), 0);
  }

  countKernelThreads(processes: SystemProcess[]): number {
    return processes.filter((process) => process.command.startsWith('[')).length;
  }

  selectProcess(pid: number): void {
    this.selectedPid = pid;
  }

  /** The selected row; none chosen yet (or it ended) — the first one, as htop */
  isSelected(row: ProcessRow, index: number): boolean {
    const known = this.selectedPid !== null && this._lastRows.some((item) => item.process.pid === this.selectedPid);
    return known ? row.process.pid === this.selectedPid : index === 0;
  }

  private moveSelection(step: number): void {
    const rows = this._lastRows;
    if (rows.length === 0) {
      return;
    }
    const current = rows.findIndex((row) => row.process.pid === this.selectedPid);
    const index = Math.max(0, Math.min(rows.length - 1, (current < 0 ? 0 : current) + step));
    this.selectedPid = rows[index].process.pid;
  }

  getProcessMemoryPercent(process: SystemProcess, totalMemoryBytes: number): number {
    if (totalMemoryBytes <= 0) {
      return 0;
    }

    return (process.residentMemoryBytes / totalMemoryBytes) * 100;
  }

  clampPercent(value: number): number {
    return Math.max(0, Math.min(100, value));
  }

  formatBytes(bytes: number): string {
    if (!Number.isFinite(bytes) || bytes <= 0) {
      return '0 B';
    }

    const units = ['B', 'KiB', 'MiB', 'GiB', 'TiB'];
    const index = Math.min(Math.floor(Math.log(bytes) / Math.log(1024)), units.length - 1);

    return `${(bytes / Math.pow(1024, index)).toFixed(1)}${units[index]}`;
  }

  formatRate(bytesPerSecond: number | null): string {
    if (bytesPerSecond === null) {
      return 'N/A';
    }
    return bytesPerSecond > 0 ? `${this.formatBytes(bytesPerSecond)}/s` : '0 B/s';
  }

  formatUptime(seconds: number): string {
    const safeSeconds = Math.max(0, Math.floor(seconds));
    const days = Math.floor(safeSeconds / 86400);
    const hours = Math.floor((safeSeconds % 86400) / 3600);
    const minutes = Math.floor((safeSeconds % 3600) / 60);
    const remainingSeconds = safeSeconds % 60;

    const time = [
      String(hours).padStart(2, '0'),
      String(minutes).padStart(2, '0'),
      String(remainingSeconds).padStart(2, '0'),
    ].join(':');

    return days > 0 ? `${days} days, ${time}` : time;
  }

  /** The keys at the bottom and on the keyboard do the same */
  handleFunctionKey(key: string): void {
    switch (key) {
      case 'F1':
        this.helpOpen = !this.helpOpen;
        break;
      case 'F3':
        this.startInput('search');
        break;
      case 'F4':
        this.startInput('filter');
        break;
      case 'F5':
        this.toggleTree();
        break;
      case 'F6':
        this.nextSort();
        break;
      case 'F10':
        this.setViewMode('monitor');
        break;
      default:
        break;
    }
  }

  @HostListener('window:keydown', ['$event'])
  onWindowKeydown(event: KeyboardEvent): void {
    if (this.viewMode !== 'htop') {
      return;
    }
    if (this.functionKeys.some((item) => item.key === event.key)) {
      event.preventDefault();
      this.handleFunctionKey(event.key);
    } else if (event.key === 'Escape') {
      this.helpOpen = false;
    }
  }

  startInput(mode: InputMode): void {
    this.inputMode = mode;
    this.htopTab = 'main';
    // the field is in the template whatever the mode: focus after the label changes
    setTimeout(() => document.getElementById('htop-process-input')?.focus());
  }

  onInput(event: Event, processes: SystemProcess[]): void {
    const target = event.target;
    if (!(target instanceof HTMLInputElement)) {
      return;
    }
    if (this.inputMode === 'filter') {
      this.processFilter = target.value;
    } else {
      this.searchQuery = target.value;
      this.findNext(processes, 0);
    }
  }

  /** F3 / Enter in the search: the next row that matches, from the selected one on; the list stays whole */
  findNext(processes: SystemProcess[], from?: number): void {
    const query = this.searchQuery.trim().toLowerCase();
    if (!query) {
      return;
    }
    const rows = this.getRows(processes);
    const start = from ?? rows.findIndex((row) => row.process.pid === this.selectedPid) + 1;
    for (let step = 0; step < rows.length; step++) {
      const index = (start + step) % rows.length;
      if (matches(rows[index].process, query)) {
        this.selectedPid = rows[index].process.pid;
        return;
      }
    }
  }

  onInputKeydown(event: KeyboardEvent, processes: SystemProcess[]): void {
    if (event.key === 'Enter' && this.inputMode === 'search') {
      event.preventDefault();
      this.findNext(processes);
    } else if (event.key === 'Escape') {
      (event.target as HTMLElement).blur();
      this.searchQuery = '';
    }
  }

  clearInput(): void {
    if (this.inputMode === 'filter') {
      this.processFilter = '';
    } else {
      this.searchQuery = '';
    }
  }

  get inputValue(): string {
    return this.inputMode === 'filter' ? this.processFilter : this.searchQuery;
  }

  onProcessKeydown(event: KeyboardEvent): void {
    const key = event.key.toLowerCase();
    if (event.key === 'ArrowDown' || key === 'j') {
      event.preventDefault();
      this.moveSelection(1);
    } else if (event.key === 'ArrowUp' || key === 'k') {
      event.preventDefault();
      this.moveSelection(-1);
    } else if (event.key === '/') {
      event.preventDefault();
      this.startInput('search');
    } else if (event.key === '\\') {
      event.preventDefault();
      this.startInput('filter');
    } else if (key === 'p') {
      this.processSort = 'cpu';
      this.sortDescending = true;
    } else if (key === 'm') {
      this.processSort = 'memory';
      this.sortDescending = true;
    } else if (key === 't') {
      this.toggleTree();
    }
  }

  private compare(a: SystemProcess, b: SystemProcess): number {
    let comparison: number;
    switch (this.processSort) {
      case 'cpu':
        comparison = a.cpuUsagePercent - b.cpuUsagePercent;
        break;
      case 'memory':
        comparison = a.residentMemoryBytes - b.residentMemoryBytes;
        break;
      case 'time':
        comparison = a.uptimeSeconds - b.uptimeSeconds;
        break;
      case 'name':
        comparison = a.command.localeCompare(b.command);
        break;
      case 'pid':
        comparison = a.pid - b.pid;
        break;
    }
    return (this.sortDescending ? -comparison : comparison) || a.pid - b.pid;
  }
}

function matches(process: SystemProcess, query: string): boolean {
  return (
    process.command.toLowerCase().includes(query) ||
    process.user.toLowerCase().includes(query) ||
    String(process.pid).includes(query)
  );
}

/**
 * htop's tree: children under their parent, siblings in the order of the sort. A process whose parent is not in the
 * list (filtered out, or outside the container) is a root.
 */
export function buildTree(sorted: SystemProcess[]): ProcessRow[] {
  const pids = new Set(sorted.map((process) => process.pid));
  const children = new Map<number, SystemProcess[]>();
  const roots: SystemProcess[] = [];

  for (const process of sorted) {
    if (process.parentPid !== process.pid && pids.has(process.parentPid)) {
      const list = children.get(process.parentPid) ?? [];
      list.push(process);
      children.set(process.parentPid, list);
    } else {
      roots.push(process);
    }
  }

  const rows: ProcessRow[] = [];
  const visit = (process: SystemProcess, indent: string, last: boolean, depth: number) => {
    rows.push({ process, prefix: depth === 0 ? '' : `${indent}${last ? '└─ ' : '├─ '}` });
    const kids = children.get(process.pid) ?? [];
    const childIndent = depth === 0 ? '' : `${indent}${last ? '   ' : '│  '}`;
    kids.forEach((child, index) => visit(child, childIndent, index === kids.length - 1, depth + 1));
  };
  roots.forEach((root) => visit(root, '', true, 0));
  return rows;
}
