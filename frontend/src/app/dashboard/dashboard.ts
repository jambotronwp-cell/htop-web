import { AsyncPipe, DecimalPipe, JsonPipe } from '@angular/common';
import { Component, inject } from '@angular/core';

import { SystemMetricsService } from '../core/services/system-metrics.service';
import { SystemProcess } from '../core/models/system-process.model';

type ProcessSort = 'cpu' | 'memory' | 'name' | 'pid';
type DashboardView = 'monitor' | 'htop' | 'htop-original';
type OriginalTab = 'main' | 'io';

@Component({
  selector: 'app-dashboard',
  standalone: true,
  imports: [AsyncPipe, DecimalPipe, JsonPipe],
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

  readonly originalFunctionKeys = [
    { key: 'F1', label: 'Help' },
    { key: 'F2', label: 'Setup' },
    { key: 'F3', label: 'Search' },
    { key: 'F4', label: 'Filter' },
    { key: 'F5', label: 'Tree' },
    { key: 'F6', label: 'SortBy' },
    { key: 'F7', label: 'Nice-' },
    { key: 'F8', label: 'Nice+' },
    { key: 'F9', label: 'Kill' },
    { key: 'F10', label: 'Quit' },
  ];

  viewMode: DashboardView = 'monitor';
  htopOriginalTab: OriginalTab = 'main';

  processFilter = '';
  processSort: ProcessSort = 'cpu';
  sortDescending = true;
  selectedOriginalProcessIndex = 0;

  setViewMode(mode: DashboardView): void {
    this.viewMode = mode;
  }

  setHtopOriginalTab(tab: OriginalTab): void {
    this.htopOriginalTab = tab;
  }

  getSortedProcesses(processes: SystemProcess[]): SystemProcess[] {
    const query = this.processFilter.trim().toLowerCase();

    return processes
      .filter(
        (process) =>
          process.command.toLowerCase().includes(query) || process.user.toLowerCase().includes(query)
          || String(process.pid).includes(query),
      )
      .sort((a, b) => {
        let comparison: number;

        switch (this.processSort) {
          case 'cpu':
            comparison = a.cpuUsagePercent - b.cpuUsagePercent;
            break;
          case 'memory':
            comparison = a.residentMemoryBytes - b.residentMemoryBytes;
            break;
          case 'name':
            comparison = a.name.localeCompare(b.name);
            break;
          case 'pid':
            comparison = a.pid - b.pid;
            break;
        }

        return this.sortDescending ? -comparison : comparison;
      });
  }

  getSortedProcessesForOriginal(processes: SystemProcess[]): SystemProcess[] {
    return this.getSortedProcesses(processes);
  }

  sortBy(column: ProcessSort): void {
    if (this.processSort === column) {
      this.sortDescending = !this.sortDescending;
    } else {
      this.processSort = column;
      this.sortDescending = true;
    }
  }

  countRunningProcesses(processes: SystemProcess[]): number {
    return processes.filter((process) => process.state === 'R').length;
  }

  selectOriginalProcess(index: number): void {
    this.selectedOriginalProcessIndex = index;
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

  handleOriginalFunctionKey(key: string): void {
    switch (key) {
      case 'F3':
      case 'F4':
        document.getElementById('original-process-filter')?.focus();
        break;

      case 'F6':
        this.sortBy('cpu');
        break;

      case 'F10':
        this.setViewMode('htop');
        break;

      default:
        break;
    }
  }

  onOriginalFilterInput(event: Event): void {
    const target = event.target;

    if (target instanceof HTMLInputElement) {
      this.processFilter = target.value;
      this.selectedOriginalProcessIndex = 0;
    }
  }

  clearProcessFilter(): void {
    this.processFilter = '';
    this.selectedOriginalProcessIndex = 0;
  }

  onOriginalProcessKeydown(event: KeyboardEvent): void {
    if (event.key === 'ArrowDown' || event.key.toLowerCase() === 'j') {
      event.preventDefault();
      this.selectedOriginalProcessIndex++;
    } else if (event.key === 'ArrowUp' || event.key.toLowerCase() === 'k') {
      event.preventDefault();
      this.selectedOriginalProcessIndex = Math.max(0, this.selectedOriginalProcessIndex - 1);
    } else if (event.key === '/') {
      event.preventDefault();
      document.getElementById('original-process-filter')?.focus();
    } else if (event.key.toLowerCase() === 'p') {
      this.sortBy('cpu');
    } else if (event.key.toLowerCase() === 'm') {
      this.sortBy('memory');
    }
  }
}
