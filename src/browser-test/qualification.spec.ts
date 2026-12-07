import { Component, ElementRef } from '@angular/core';
import { EventBusService } from './app/com/jwebmp/core/base/angular/client/services/EventBusService/EventBusService';
import { OnClickListenerDirective } from './app/com/jwebmp/core/base/angular/modules/directives/OnClickListenerDirective/OnClickListenerDirective';
import { bootstrapApplication } from '@angular/platform-browser';
import { QualificationFixtureComponent } from './app/com/jwebmp/core/base/angular/services/compiler/QualificationFixtureComponent/QualificationFixtureComponent';

describe('generated JWebMP application', () => {
  it('updates the browser DOM from a Java-authored click binding', async () => {
    const host = document.createElement('qualification-root');
    document.body.append(host);
    const app = await bootstrapApplication(QualificationFixtureComponent);
    try {
      const output = host.querySelector('#qualification-output');
      const button = host.querySelector<HTMLButtonElement>('#qualification-button');
      expect(output?.textContent).toBe('0');
      button?.click();
      await app.whenStable();
      expect(output?.textContent).toBe('1');
    } finally {
      app.destroy();
      host.remove();
    }
  });
});

@Component({
  selector: 'qualification-transport-root',
  imports: [OnClickListenerDirective],
  template: '<button id="send" clickClassName="fixture.events.Click">Send</button>' +
    '<button id="confirm" clickClassName="fixture.events.Click" confirm>Confirm first</button>'
})
class TransportFixture {}

describe('generated Client click listener', () => {
  it('passes a real click to the transport and leaves confirmation clicks for their handler', async () => {
    const send = jasmine.createSpy('send');
    const host = document.createElement('qualification-transport-root');
    document.body.append(host);
    const app = await bootstrapApplication(TransportFixture, {
      providers: [{ provide: EventBusService, useValue: { send } }]
    });
    try {
      const sendButton = host.querySelector<HTMLButtonElement>('#send')!;
      const confirmButton = host.querySelector<HTMLButtonElement>('#confirm')!;
      sendButton.click();
      expect(send).toHaveBeenCalledOnceWith('ajax', {eventClass: 'fixture.events.Click'}, 'onClick',
        jasmine.any(MouseEvent), jasmine.any(ElementRef));
      expect(send.calls.mostRecent().args[4].nativeElement).toBe(sendButton);

      confirmButton.click();
      expect(send).toHaveBeenCalledTimes(1);
    } finally {
      app.destroy();
      host.remove();
    }
  });
});
