import { ComponentFixture, TestBed } from '@angular/core/testing';

import { ChangesComponent } from './changes.component';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ChangeService } from './change.service';

describe('ChangesComponent', () => {
  let component: ChangesComponent;
  let fixture: ComponentFixture<ChangesComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      providers: [ChangeService, provideHttpClient(), provideHttpClientTesting()],
      imports: [ChangesComponent]
    })
    .compileComponents();
    
    fixture = TestBed.createComponent(ChangesComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });

  it('should display entry first and last names in the correct columns', async () => {
    const http = TestBed.inject(HttpTestingController);
    http.expectOne('/api/v1/changes/state').flush([]);
    http.expectOne('/api/v1/changes/cancellation').flush([]);
    http.expectOne('/api/v1/changes/entries').flush([
      { name: 'Otto', givenName: 'Klara', date: '2025-06-30' },
      { name: 'Sterzenbach', givenName: 'Till', date: '2025-07-07' }
    ]);
    await fixture.whenStable();
    fixture.detectChanges();

    const entriesGrid = fixture.nativeElement.querySelector('.entries-grid') as HTMLElement;
    const cells = entriesGrid.querySelectorAll('span');
    expect(cells[3].textContent?.trim()).toBe('Klara');
    expect(cells[4].textContent?.trim()).toBe('Otto');
    expect(cells[6].textContent?.trim()).toBe('Till');
    expect(cells[7].textContent?.trim()).toBe('Sterzenbach');
  });
});
