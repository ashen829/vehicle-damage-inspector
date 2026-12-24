import { ChangeDetectionStrategy, Component } from '@angular/core';
import { PageHeader } from '@vehicle-inspector/ui';

@Component({
  selector: 'app-root',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [PageHeader],
  template: `
    <ui-page-header heading="Vehicle Inspection" />
    <main>
      <p>Open the link or scan the code you were given to start an inspection.</p>
    </main>
  `,
})
export class App {}
