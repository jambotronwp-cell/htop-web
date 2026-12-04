import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, timer, switchMap, shareReplay, catchError, of, map } from 'rxjs';

import { SystemMetrics } from '../models/system-metrics.model';
import { SystemProcess } from '../models/system-process.model';
import { LinuxDetails } from '../models/linux-details.model';
import { CpuDetails } from '../models/cpu-details.model';
import { LinuxMemory } from '../models/linux-memory.model';
import { LinuxDisk } from '../models/linux-disk.model';
import { LinuxNetwork } from '../models/linux-network.model';

@Injectable({
  providedIn: 'root',
})
export class SystemMetricsService {
  private readonly http = inject(HttpClient);

  private readonly refreshInterval = 1000;

  readonly metrics$: Observable<SystemMetrics | null> = timer(0, this.refreshInterval).pipe(
    switchMap(() =>
      this.http.get<SystemMetrics>('/api/system/metrics').pipe(
        catchError((error: unknown) => {
          console.error('Failed to load system metrics', error);
          return of(null);
        }),
      ),
    ),
    shareReplay({ bufferSize: 1, refCount: true }),
  );

  readonly processes$: Observable<SystemProcess[]> = timer(0, this.refreshInterval).pipe(
    switchMap(() =>
      this.http.get<SystemProcess[] | { value: SystemProcess[] }>('/api/system/processes').pipe(
        map((response) => (Array.isArray(response) ? response : (response.value ?? []))),
        catchError((error: unknown) => {
          console.error('Failed to load system processes', error);
          return of([] as SystemProcess[]);
        }),
      ),
    ),
    shareReplay({ bufferSize: 1, refCount: true }),
  );

  readonly linux$: Observable<LinuxDetails | null> = timer(0, this.refreshInterval).pipe(
    switchMap(() =>
      this.http.get<LinuxDetails>('/api/system/linux').pipe(
        catchError((error: unknown) => {
          console.error('Failed to load Linux details', error);
          return of(null);
        }),
      ),
    ),
    shareReplay({ bufferSize: 1, refCount: true }),
  );

  readonly cpu$: Observable<CpuDetails | null> = timer(0, this.refreshInterval).pipe(
    switchMap(() =>
      this.http.get<CpuDetails>('/api/system/cpu').pipe(
        catchError((error: unknown) => {
          console.error('Failed to load CPU details', error);
          return of(null);
        }),
      ),
    ),
    shareReplay({ bufferSize: 1, refCount: true }),
  );

  readonly memory$: Observable<LinuxMemory | null> = timer(0, this.refreshInterval).pipe(
    switchMap(() =>
      this.http.get<LinuxMemory>('/api/system/linux/memory').pipe(
        catchError((error: unknown) => {
          console.error('Failed to load memory details', error);
          return of(null);
        }),
      ),
    ),
    shareReplay({ bufferSize: 1, refCount: true }),
  );

  readonly disks$: Observable<LinuxDisk[]> = timer(0, 10_000).pipe(
    switchMap(() =>
      this.http.get<LinuxDisk[]>('/api/system/linux/disks').pipe(
        catchError((error: unknown) => {
          console.error('Failed to load disk details', error);
          return of([] as LinuxDisk[]);
        }),
      ),
    ),
    shareReplay({ bufferSize: 1, refCount: true }),
  );

  readonly network$: Observable<LinuxNetwork[]> = timer(0, this.refreshInterval).pipe(
    switchMap(() =>
      this.http.get<LinuxNetwork[]>('/api/system/linux/network').pipe(
        catchError((error: unknown) => {
          console.error('Failed to load network details', error);
          return of([] as LinuxNetwork[]);
        }),
      ),
    ),
    shareReplay({ bufferSize: 1, refCount: true }),
  );
}
