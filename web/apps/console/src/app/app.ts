import { ChangeDetectionStrategy, Component } from '@angular/core';
import { PageHeader } from '@vehicle-inspector/ui';

@Component({
  selector: 'app-root',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [PageHeader],
  template: `
    <ui-page-header heading="Inspection Console" />
    <main>
      <p>Sign-in is not available yet.</p>
    </main>
  `,
})
export class App {}
