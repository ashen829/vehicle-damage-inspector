import { TestBed } from '@angular/core/testing';
import { PageHeader } from './page-header';

describe('PageHeader', () => {
  it('shows the heading as the only level one heading', async () => {
    const fixture = TestBed.createComponent(PageHeader);
    fixture.componentRef.setInput('heading', 'Example');
    await fixture.whenStable();

    const headings = (fixture.nativeElement as HTMLElement).querySelectorAll('h1');
    expect(Array.from(headings, (heading) => heading.textContent.trim())).toEqual(['Example']);
  });
});
