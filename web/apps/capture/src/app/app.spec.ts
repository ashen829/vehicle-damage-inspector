import { TestBed } from '@angular/core/testing';
import { App } from './app';

describe('App', () => {
  it('shows its title in the shared page header', async () => {
    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();

    const header = (fixture.nativeElement as HTMLElement).querySelector('ui-page-header');
    expect(header?.textContent.trim()).toBe('Vehicle Inspection');
  });
});
