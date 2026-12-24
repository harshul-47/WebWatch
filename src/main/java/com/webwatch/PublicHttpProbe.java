package com.webwatch;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import javax.net.ssl.*;

/** Direct, IPv4-only HTTP probe. DNS is resolved once and the connection uses the vetted IP.
 * Redirects are not followed; responses are not downloaded or retained. */
public final class PublicHttpProbe {
    public record Result(Integer httpStatus,int latencyMs,String outcome,String error,java.time.Instant certExpiresAt) {
        public Result(Integer httpStatus,int latencyMs,String outcome,String error){this(httpStatus,latencyMs,outcome,error,null);}
    }
    public static URI validate(String target) {
        if(target==null || target.length()>2048) throw new IllegalArgumentException("Invalid URL");
        URI u=URI.create(target);
        String scheme=u.getScheme(),host=u.getHost();
        if(host==null || !host.contains(".") || host.endsWith(".") || u.getRawUserInfo()!=null ||
            u.getRawFragment()!=null || u.getRawQuery()!=null || scheme==null ||
            !(scheme.equalsIgnoreCase("https") || scheme.equalsIgnoreCase("http")))
            throw new IllegalArgumentException("Use a public HTTP(S) URL without credentials, query or fragment");
        int port=scheme.equalsIgnoreCase("https")?443:80;
        if(u.getPort()!=-1 && u.getPort()!=port) throw new IllegalArgumentException("Non-standard port");
        return URI.create(u.toASCIIString());
    }
    static boolean isPublic(InetAddress a) {
        byte[] b=a.getAddress();
        if(b.length!=4 || a.isAnyLocalAddress() || a.isLoopbackAddress() || a.isLinkLocalAddress() ||
            a.isSiteLocalAddress() || a.isMulticastAddress()) return false;
        int x=b[0]&255,y=b[1]&255,z=b[2]&255;
        return !(x==0 || x==10 || x==127 || x>=224 || (x==100 && y>=64 && y<=127) ||
            (x==169 && y==254) || (x==172 && y>=16 && y<=31) ||
            (x==192 && (y==168 || y==0 || y==88 || (y==0 && z==2))) ||
            (x==198 && (y==18 || y==19 || (y==51 && z==100))) ||
            (x==203 && y==0 && z==113) || (x==192 && y==0 && z==2) || (x==168 && y==63 && z==129 && (b[3]&255)==16));
    }
    static InetAddress resolve(String host) throws IOException {
        InetAddress chosen=null;
        for(InetAddress addr:InetAddress.getAllByName(host)) {
            if(addr instanceof Inet4Address) {
                if(!isPublic(addr)) throw new IOException("Blocked destination");
                if(chosen==null) chosen=addr;
            }
        }
        if(chosen==null) throw new IOException("No public IPv4");
        return chosen;
    }
    public Result check(String target,int timeout) {
        long start=System.nanoTime(),deadline=start+timeout*1_000_000L;
        try {
            URI u=validate(target);
            boolean tls=u.getScheme().equalsIgnoreCase("https");
            int port=tls?443:80;
            InetAddress addr=resolve(u.getHost());
            try(Socket raw=new Socket()) {
                raw.connect(new InetSocketAddress(addr,port),remaining(deadline));
                raw.setSoTimeout(remaining(deadline));
                if(tls) {
                    SSLSocketFactory factory=(SSLSocketFactory)SSLSocketFactory.getDefault();
                    try(SSLSocket secure=(SSLSocket)factory.createSocket(raw,u.getHost(),port,true)) {
                        SSLParameters params=secure.getSSLParameters();
                        params.setEndpointIdentificationAlgorithm("HTTPS");
                        secure.setSSLParameters(params);
                        secure.setSoTimeout(remaining(deadline));
                        secure.startHandshake();
                        var cert=(java.security.cert.X509Certificate)secure.getSession().getPeerCertificates()[0];
                        var result=request(secure,u,start,deadline);
                        return new Result(result.httpStatus(),result.latencyMs(),result.outcome(),result.error(),cert.getNotAfter().toInstant());
                    }
                }
                return request(raw,u,start,deadline);
            }
        } catch (SocketTimeoutException ex) { return new Result(null,elapsed(start),"DOWN","TIMEOUT"); }
          catch (SSLException ex) { return new Result(null,elapsed(start),"DOWN","TLS_ERROR"); }
          catch (Exception ex) { return new Result(null,elapsed(start),"DOWN","CONNECTION_OR_BLOCKED"); }
    }
    private Result request(Socket socket,URI u,long start,long deadline) throws IOException {
        String path=u.getRawPath();
        if(path==null || path.isEmpty()) path="/";
        String req="GET "+path+" HTTP/1.1\r\nHost: "+u.getHost()+"\r\nUser-Agent: WebWatch/0.1\r\nAccept: */*\r\nConnection: close\r\n\r\n";
        socket.getOutputStream().write(req.getBytes(StandardCharsets.US_ASCII));
        socket.getOutputStream().flush();
        InputStream in=socket.getInputStream();
        StringBuilder line=new StringBuilder();
        for(int n=0;n<1024;n++) {
            socket.setSoTimeout(remaining(deadline));
            int c=in.read();
            if(c<0 || c=='\n') break;
            if(c!='\r') line.append((char)c);
        }
        String[] pieces=line.toString().split(" ",3);
        if(pieces.length<2 || !pieces[0].matches("HTTP/1\\.[01]") || !pieces[1].matches("[1-5][0-9]{2}")) throw new IOException("Invalid HTTP response");
        int code=Integer.parseInt(pieces[1]),ms=elapsed(start);
        String outcome=(code>=200 && code<400)?(ms>=1000?"DEGRADED":"UP"):"DOWN";
        return new Result(code,ms,outcome,code>=400?"HTTP_"+code:null);
    }
    private static int remaining(long deadline) throws SocketTimeoutException {
        long ms=(deadline-System.nanoTime())/1_000_000L;
        if(ms<=0) throw new SocketTimeoutException();
        return (int)ms;
    }
    private static int elapsed(long start) { return (int)Math.min(Integer.MAX_VALUE,(System.nanoTime()-start)/1_000_000L); }
}
