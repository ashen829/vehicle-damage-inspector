import { ChangeDetectionStrategy, Component, input } from '@angular/core';

@Component({
  selector: 'ui-page-header',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<header>
    <h1>{{ heading() }}</h1>
  </header>`,
  styles: `
    header {
      padding: 1rem;
      color: #fff;
      background: #14384f;
    }

    h1 {
      margin: 0;
      font-size: 1.25rem;
      line-height: 1.4;
    }
  `,
})
export class PageHeader {
  readonly heading = input.required<string>();
}
