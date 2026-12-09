import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { finalize } from 'rxjs';
interface ModelAnswer { model: string; text: string; elapsedMs: number; }
interface ChatResponse { mode: string; first: ModelAnswer; second: ModelAnswer; elapsedMs: number; }
@Component({
  selector: 'app-root', imports: [FormsModule],
  templateUrl: './app.component.html'
})
export class AppComponent {
  private readonly http = inject(HttpClient);
  readonly prompt = signal('');
  readonly busy = signal(false);
  readonly result = signal<ChatResponse | null>(null);
  readonly error = signal('');
  submit(): void {
    const prompt = this.prompt().trim();
    if (!prompt || prompt.length > 12000 || this.busy()) return;
    this.busy.set(true); this.result.set(null); this.error.set('');
    this.http.post<ChatResponse>('/api/chat', {prompt}).pipe(finalize(() => this.busy.set(false))).subscribe({
      next: response => this.result.set(response),
      error: (e: HttpErrorResponse) => this.error.set(typeof e.error?.message === 'string' ? e.error.message : 'Request failed. Check the backend and provider configuration.')
    });
  }
}
