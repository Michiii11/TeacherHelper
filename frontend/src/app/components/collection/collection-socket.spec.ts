import { fakeAsync, tick } from '@angular/core/testing';
import { Subject } from 'rxjs';
import { CollectionComponent } from './collection.component';

describe('CollectionComponent socket lifecycle', () => {
  class FakeSocket {
    static readonly CONNECTING = 0;
    static readonly OPEN = 1;
    static readonly CLOSED = 3;
    readyState = FakeSocket.CONNECTING;
    onopen: (() => void) | null = null;
    onclose: ((event: { code: number; reason: string }) => void) | null = null;
    onmessage: ((event: { data: string }) => void) | null = null;
    onerror: ((event: unknown) => void) | null = null;

    constructor(_url: string) { sockets.push(this); }
    open(): void { this.readyState = FakeSocket.OPEN; this.onopen?.(); }
    close(): void {
      this.readyState = FakeSocket.CLOSED;
      this.onclose?.({ code: 1000, reason: 'test' });
    }
  }

  let originalSocket: typeof WebSocket;
  let component: any;
  let sockets: FakeSocket[];

  beforeEach(() => {
    sockets = [];
    originalSocket = window.WebSocket;
    window.WebSocket = FakeSocket as unknown as typeof WebSocket;
    component = Object.create(CollectionComponent.prototype);
    Object.assign(component, {
      schoolId: 'test-collection',
      socketDestroyed: false,
      destroy$: new Subject<void>(),
      navbarActions: { clearAll: jasmine.createSpy('clearAll') },
      service: { getCollectionSocketUrl: () => 'wss://local.invalid/test' },
      refreshExplorerData: jasmine.createSpy('refreshExplorerData'),
      isAuthPage: () => false,
    });
  });
  afterEach(() => {
    component.ngOnDestroy();
    window.WebSocket = originalSocket;
  });

  it('keeps one live connection and handles update events', fakeAsync(() => {
    component.connectCollectionSocket();
    sockets[0].open();
    component.connectCollectionSocket();
    expect(sockets.length).toBe(1);
    sockets[0].onmessage?.({ data: 'update' });
    expect(component.refreshExplorerData).toHaveBeenCalledTimes(1);
  }));

  it('closes the live socket and never reconnects after leaving', fakeAsync(() => {
    component.connectCollectionSocket();
    sockets[0].open();
    component.ngOnDestroy();
    expect(sockets[0].readyState).toBe(FakeSocket.CLOSED);
    tick(4000);
    expect(sockets.length).toBe(1);
  }));

  it('cancels a pending reconnect on navigation', fakeAsync(() => {
    component.connectCollectionSocket();
    sockets[0].open();
    sockets[0].close();
    component.ngOnDestroy();
    tick(4000);
    expect(sockets.length).toBe(1);
  }));

  it('closes a connection still being established', fakeAsync(() => {
    component.connectCollectionSocket();
    component.ngOnDestroy();
    expect(sockets[0].readyState).toBe(FakeSocket.CLOSED);
    tick(4000);
    expect(sockets.length).toBe(1);
  }));

  it('reconnects once after a connection loss while active', fakeAsync(() => {
    component.connectCollectionSocket();
    sockets[0].open();
    sockets[0].close();
    tick(3000);
    expect(sockets.length).toBe(2);
    sockets[1].open();
    sockets[1].onmessage?.({ data: 'update' });
    expect(component.refreshExplorerData).toHaveBeenCalledTimes(1);
  }));
});
