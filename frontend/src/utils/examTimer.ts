export interface TimerSync {
  deadlineMs: number;
  clientSkewMs: number;
}

export function computeServerSkew(serverTimeIso: string, clientNowMs: number = Date.now()): number {
  const serverMs = new Date(serverTimeIso).getTime();
  if (isNaN(serverMs)) return 0;
  return serverMs - clientNowMs;
}

export function computeRemainingSeconds(deadlineIso: string, clientSkewMs: number): number {
  const deadlineMs = new Date(deadlineIso).getTime();
  if (isNaN(deadlineMs)) return 0;
  const currentSyncedTime = Date.now() + clientSkewMs;
  return Math.max(0, Math.floor((deadlineMs - currentSyncedTime) / 1000));
}

export function formatTimeRemaining(totalSeconds: number): string {
  const minutes = Math.floor(totalSeconds / 60);
  const seconds = totalSeconds % 60;
  return `${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}`;
}

export class SerializedSaveQueue {
  private queue: Array<() => Promise<void>> = [];
  private isProcessing = false;

  async enqueue(task: () => Promise<void>): Promise<void> {
    return new Promise((resolve, reject) => {
      this.queue.push(async () => {
        try {
          await task();
          resolve();
        } catch (err) {
          reject(err);
        }
      });
      this.processNext();
    });
  }

  private async processNext() {
    if (this.isProcessing || this.queue.length === 0) return;
    this.isProcessing = true;
    const current = this.queue.shift();
    if (current) {
      try {
        await current();
      } finally {
        this.isProcessing = false;
        this.processNext();
      }
    }
  }

  async flush(): Promise<void> {
    while (this.queue.length > 0 || this.isProcessing) {
      await new Promise((r) => setTimeout(r, 50));
    }
  }
}
